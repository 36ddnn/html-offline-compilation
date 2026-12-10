package com.wyhtml.js.apk;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 直接改 Android 二进制资源：字符串池重建 + 属性整数改写。
 * 只依赖 java.io，纯 Java 实现，方便在电脑上验证。
 */
final class BinXml {

    static final int CHUNK_STRING_POOL = 0x0001;
    static final int CHUNK_XML_START_ELEMENT = 0x0102;

    private BinXml() {
    }

    // ---------------- 字符串池 ----------------

    /** 找到资源里的第一个字符串池（XML 在偏移 8 之后，arsc 在偏移 12 之后） */
    static int findPool(byte[] d, int start) {
        int pos = start;
        while (pos + 8 <= d.length) {
            int type = Der.readShort(d, pos);
            int size = Der.readInt(d, pos + 4);
            if (size <= 0) break;
            if (type == CHUNK_STRING_POOL) return pos;
            pos += size;
        }
        return -1;
    }

    static String[] readStrings(byte[] d, int poolOff) {
        int count = Der.readInt(d, poolOff + 8);
        int flags = Der.readInt(d, poolOff + 16);
        int stringsStart = Der.readInt(d, poolOff + 20);
        boolean utf8 = (flags & 0x100) != 0;
        String[] out = new String[count];
        for (int i = 0; i < count; i++) {
            int off = Der.readInt(d, poolOff + 28 + i * 4);
            out[i] = decodeString(d, poolOff + stringsStart + off, utf8);
        }
        return out;
    }

    private static String decodeString(byte[] d, int pos, boolean utf8) {
        if (utf8) {
            int len = d[pos] & 0xFF;
            if ((len & 0x80) != 0) {
                len = ((len & 0x7F) << 8) | (d[pos + 1] & 0xFF);
                pos += 2;
            } else {
                pos += 1;
            }
            int byteLen = d[pos] & 0xFF;
            if ((byteLen & 0x80) != 0) {
                byteLen = ((byteLen & 0x7F) << 8) | (d[pos + 1] & 0xFF);
                pos += 2;
            } else {
                pos += 1;
            }
            try {
                return new String(d, pos, byteLen, "UTF-8");
            } catch (Exception e) {
                return "";
            }
        } else {
            int len = Der.readShort(d, pos);
            if ((len & 0x8000) != 0) {
                len = ((len & 0x7FFF) << 16) | Der.readShort(d, pos + 2);
                pos += 4;
            } else {
                pos += 2;
            }
            try {
                return new String(d, pos, len * 2, "UTF-16LE");
            } catch (Exception e) {
                return "";
            }
        }
    }

    /** 用新的字符串数组重建池（统一写 UTF-8），再把整块替换回文件 */
    static byte[] replacePool(byte[] d, int poolOff, String[] strings) {
        int oldSize = Der.readInt(d, poolOff + 4);
        int styleCount = Der.readInt(d, poolOff + 12);
        int oldStylesStart = Der.readInt(d, poolOff + 24);

        ByteArrayOutputStream data = new ByteArrayOutputStream();
        int[] offsets = new int[strings.length];
        for (int i = 0; i < strings.length; i++) {
            offsets[i] = data.size();
            byte[] u8 = Der.utf8Bytes(strings[i] == null ? "" : strings[i]);
            int utf16Len = strings[i] == null ? 0 : strings[i].length();
            if (utf16Len > 0x7F) {
                data.write(0x80 | ((utf16Len >> 8) & 0x7F));
                data.write(utf16Len & 0xFF);
            } else {
                data.write(utf16Len);
            }
            if (u8.length > 0x7F) {
                data.write(0x80 | ((u8.length >> 8) & 0x7F));
                data.write(u8.length & 0xFF);
            } else {
                data.write(u8.length);
            }
            data.write(u8, 0, u8.length);
            data.write(0);
        }
        byte[] strData = data.toByteArray();

        byte[] styleBlock = new byte[0];
        if (styleCount > 0 && oldStylesStart > 0) {
            int end = poolOff + oldSize;
            styleBlock = new byte[end - (poolOff + oldStylesStart)];
            System.arraycopy(d, poolOff + oldStylesStart, styleBlock, 0, styleBlock.length);
        }

        int headerSize = 28;
        int stringsStart = headerSize + strings.length * 4 + styleCount * 4;
        int stylesStart = styleCount > 0 ? stringsStart + strData.length : 0;
        int bodyLen = stringsStart + strData.length + styleBlock.length;
        int total = (bodyLen + 3) & ~3; // 字符串池长度必须 4 字节对齐

        ByteArrayOutputStream o = new ByteArrayOutputStream(total);
        o.write(0x01); o.write(0x00);            // type = string pool（小端）
        o.write(0x1C); o.write(0x00);            // headerSize = 28
        writeInt(o, total);
        writeInt(o, strings.length);
        writeInt(o, styleCount);
        writeInt(o, 0x100);                      // UTF-8
        writeInt(o, stringsStart);
        writeInt(o, stylesStart);
        for (int off : offsets) writeInt(o, off);
        if (styleCount > 0) {
            // 样式偏移保持相对 stylesStart 不变
            for (int i = 0; i < styleCount; i++) {
                writeInt(o, Der.readInt(d, poolOff + 28 + strings.length * 4 + i * 4));
            }
        }
        o.write(strData, 0, strData.length);
        if (styleBlock.length > 0) o.write(styleBlock, 0, styleBlock.length);
        for (int i = bodyLen; i < total; i++) o.write(0);

        byte[] newPool = o.toByteArray();
        byte[] rest = new byte[d.length - (poolOff + oldSize)];
        System.arraycopy(d, poolOff + oldSize, rest, 0, rest.length);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(d, 0, poolOff);
        out.write(newPool, 0, newPool.length);
        out.write(rest, 0, rest.length);
        byte[] result = out.toByteArray();
        // 根块大小 = 文件长度
        byte[] len = Der.int4(result.length);
        System.arraycopy(len, 0, result, 4, 4);
        return result;
    }

    /** 把与 find 相同的字符串替换成 repl（按值匹配，替换后索引不变） */
    static byte[] replaceByValue(byte[] d, int poolOff, String find, String repl) {
        String[] strings = readStrings(d, poolOff);
        boolean hit = false;
        for (int i = 0; i < strings.length; i++) {
            if (find.equals(strings[i])) {
                strings[i] = repl;
                hit = true;
            }
        }
        if (!hit) return d;
        return replacePool(d, poolOff, strings);
    }

    // ---------------- 节点扫描 ----------------

    static List<Integer> elementChunks(byte[] d, int poolOff) {
        List<Integer> list = new ArrayList<>();
        int pos = poolOff;
        int poolSize = Der.readInt(d, poolOff + 4);
        pos += poolSize;
        while (pos + 8 <= d.length) {
            int type = Der.readShort(d, pos);
            int size = Der.readInt(d, pos + 4);
            if (size <= 0) break;
            if (type == CHUNK_XML_START_ELEMENT) list.add(pos);
            pos += size;
        }
        return list;
    }

    static String elementName(byte[] d, int chunkOff, String[] pool) {
        int idx = Der.readInt(d, chunkOff + 20);
        return idx >= 0 && idx < pool.length ? pool[idx] : "";
    }

    static int attrCount(byte[] d, int chunkOff) {
        return Der.readShort(d, chunkOff + 28);
    }

    static int attrStart(byte[] d, int chunkOff) {
        return chunkOff + 16 + Der.readShort(d, chunkOff + 24);
    }

    static String attrName(byte[] d, int attrOff, String[] pool) {
        int idx = Der.readInt(d, attrOff + 4);
        return idx >= 0 && idx < pool.length ? pool[idx] : "";
    }

    static String attrString(byte[] d, int attrOff, String[] pool) {
        int idx = Der.readInt(d, attrOff + 8);
        if (idx < 0 || idx >= pool.length) {
            idx = Der.readInt(d, attrOff + 16);
        }
        return idx >= 0 && idx < pool.length ? pool[idx] : null;
    }

    static int attrData(byte[] d, int attrOff) {
        return Der.readInt(d, attrOff + 16);
    }

    static void setAttrData(byte[] d, int attrOff, int value) {
        byte[] b = Der.int4(value);
        System.arraycopy(b, 0, d, attrOff + 16, 4);
    }

    static void writeInt(ByteArrayOutputStream o, int v) {
        o.write(v & 0xFF);
        o.write((v >> 8) & 0xFF);
        o.write((v >> 16) & 0xFF);
        o.write((v >> 24) & 0xFF);
    }
}