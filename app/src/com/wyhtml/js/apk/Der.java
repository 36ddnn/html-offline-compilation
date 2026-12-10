package com.wyhtml.js.apk;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;

/**
 * 极简 DER 编码器，只服务 APK 签名所需的那几种结构。
 * 纯 Java，可在电脑上跑单元验证。
 */
final class Der {

    private Der() {
    }

    /** 通用 TLV 包装 */
    static byte[] tlv(int tag, byte[] content) {
        ByteArrayOutputStream o = new ByteArrayOutputStream(content.length + 6);
        o.write(tag);
        int len = content.length;
        if (len < 0x80) {
            o.write(len);
        } else if (len <= 0xFF) {
            o.write(0x81);
            o.write(len);
        } else if (len <= 0xFFFF) {
            o.write(0x82);
            o.write((len >> 8) & 0xFF);
            o.write(len & 0xFF);
        } else if (len <= 0xFFFFFF) {
            o.write(0x83);
            o.write((len >> 16) & 0xFF);
            o.write((len >> 8) & 0xFF);
            o.write(len & 0xFF);
        } else {
            o.write(0x84);
            o.write((len >> 24) & 0xFF);
            o.write((len >> 16) & 0xFF);
            o.write((len >> 8) & 0xFF);
            o.write(len & 0xFF);
        }
        o.write(content, 0, content.length);
        return o.toByteArray();
    }

    static byte[] seq(byte[]... parts) {
        return tlv(0x30, cat(parts));
    }

    static byte[] set(byte[]... parts) {
        return tlv(0x31, cat(parts));
    }

    /** 上下文标签：constructed=true 用于 [0] EXPLICIT，false 用于隐式 */
    static byte[] ctx(int number, boolean constructed, byte[] content) {
        int tag = (constructed ? 0xA0 : 0x80) | number;
        return tlv(tag, content);
    }

    static byte[] integer(BigInteger v) {
        return tlv(0x02, v.toByteArray());
    }

    static byte[] integer(long v) {
        return integer(BigInteger.valueOf(v));
    }

    static byte[] nul() {
        return new byte[]{0x05, 0x00};
    }

    static byte[] octet(byte[] data) {
        return tlv(0x04, data);
    }

    static byte[] utf8(String s) {
        return tlv(0x0C, utf8Bytes(s));
    }

    static byte[] utcTime(String s) {
        return tlv(0x17, utf8Bytes(s));
    }

    static byte[] raw(byte[] der) {
        return der;
    }

    static byte[] oid(String dotted) {
        String[] p = dotted.split("\\.");
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(Integer.parseInt(p[0]) * 40 + Integer.parseInt(p[1]));
        for (int i = 2; i < p.length; i++) {
            long v = Long.parseLong(p[i]);
            byte[] tmp = new byte[10];
            int n = 0;
            do {
                tmp[n++] = (byte) (v & 0x7F);
                v >>= 7;
            } while (v > 0);
            for (int k = n - 1; k >= 0; k--) {
                int b = tmp[k] & 0x7F;
                if (k != 0) b |= 0x80;
                body.write(b);
            }
        }
        return tlv(0x06, body.toByteArray());
    }

    static byte[] algId(String oid, boolean withNull) {
        return withNull ? seq(oid(oid), nul()) : seq(oid(oid));
    }

    static byte[] cat(byte[]... parts) {
        int total = 0;
        for (byte[] p : parts) total += p.length;
        byte[] out = new byte[total];
        int pos = 0;
        for (byte[] p : parts) {
            System.arraycopy(p, 0, out, pos, p.length);
            pos += p.length;
        }
        return out;
    }

    static byte[] utf8Bytes(String s) {
        try {
            return s.getBytes("UTF-8");
        } catch (Exception e) {
            return s.getBytes();
        }
    }

    static byte[] unbase64(String s) {
        return android.util.Base64.decode(s, android.util.Base64.DEFAULT);
    }

    /** 小端 4 字节（Android 二进制资源全部小端） */
    static byte[] int4(int v) {
        return new byte[]{(byte) v, (byte) (v >> 8), (byte) (v >> 16), (byte) (v >> 24)};
    }

    static int readInt(byte[] d, int off) {
        return (d[off] & 0xFF) | ((d[off + 1] & 0xFF) << 8)
                | ((d[off + 2] & 0xFF) << 16) | ((d[off + 3] & 0xFF) << 24);
    }

    static int readShort(byte[] d, int off) {
        return (d[off] & 0xFF) | ((d[off + 1] & 0xFF) << 8);
    }
}