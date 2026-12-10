package com.wyhtml.js.apk;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * 生成自签名证书，并对 CERT.SF 做 PKCS#7 分离签名（APK v1 方案所需）。
 */
final class Signer {

    static final String OID_DATA = "1.2.840.113549.1.7.1";
    static final String OID_SIGNED_DATA = "1.2.840.113549.1.7.2";
    static final String OID_CONTENT_TYPE = "1.2.840.113549.1.9.3";
    static final String OID_MESSAGE_DIGEST = "1.2.840.113549.1.9.4";
    static final String OID_SHA256 = "2.16.840.1.101.3.4.2.1";
    static final String OID_SHA256_RSA = "1.2.840.113549.1.1.11";
    static final String OID_RSA = "1.2.840.113549.1.1.1";

    static class Identity {
        PrivateKey key;
        byte[] certDer;
        byte[] issuerDer;
        BigInteger serial;
        String subjectName;
    }

    /** 固定私钥（PKCS#8），保证每次发布用同一签名身份，才能覆盖升级 */
    private static final String FIXED_KEY_B64 =
            "MIIEvgIBADANBgkqhkiG9w0BAQEFAASCBKgwggSkAgEAAoIBAQDVE2tMtko4Fobx4hVEn8Wel1g1feDwm090xDu5aO5SWtX+i8YRV4AqILcHjC+OHWwi067F5ne/0B6cFPbQoHtFE1/K0WEEXmtMqr2KPHIvrYVW9c0R7R23HqeR4C7lLrXxGixDefifgKXZO6PytwFQIXPyJaHonhNtCYOm3uUCVXI1oA3NK5p2zcEZUoFFti+dkNbnMYLF79gEUznTLXoipBSiv+Ftzy14YFgS8l0sJAzvoN6pPROe4HbW3khLqDJ/03TbD2mP96yHJdBnu/T6l3MMVT3iv63joggbhdRoli5IarbfXaw8PweYnvElSMeH2iAsYuKFVBnqrS6B3jnNAgMBAAECggEAQWlXvFIN0NAhlyn3q3x892Wwv6MoJdUX/FmtmAq9duzJ2v3fzT0WbFhkt91yT+d6ZeqkMb7BrlHew72v03YgwaDj/Ghwpx2xRPT5gPFzgG19jKeiz8kCIVA40xCGdPb1BdIqGoDcMWMWBu1HNGC393h9lq202auFfSi5kMXGegNfwZ8pdtQ90Z1vbMPXLGRhaAEIwPcLejaCh4YfvSu5KoCEiqnF2WM4NGR83L7FZ06Iv14lEkex2Cb7Jmc6o6qid3eVkccekdfmswXpwzBITCPpdGRunzGhAXcqRPnmWEDqBkRwWEozXc26e92604Xmw7EmoM3J+gOWrbsZkgKOJQKBgQDky1RaQR+tf+ybC2WNm1K05iIyZU/k1PLN2ye/4WUmwJyCl0VPCdEe3CnCf8H/RAbxm6LFkuu3BFgDnCRBJj0KULZG/XkW+f5Lz2q7R9JhtkLXG3yJupkbwHZRumkLHTgo6GnSxccYHPoEFxdyTBbm+DafufsM7FqpnBTow1LFmwKBgQDuaZwRHyFiHmXczFDWma/xM0JnQKwA/yaWeJyrFPjW0m1ggcKCKkLtFi3w9TV0Y7ffIXc9iW/8ze27S34SDV2+bmDluhpldNjIs5mvGZm/5forh9JXZsoGSJP3RXxhO7NLr+f4FJ5ojdrteQBUS5BwwgcngTLabC18JjXysQRotwKBgQDBwukHHowDVYk9rSMuD9K1XQitAVvuAeI3MFizieEuNoTVm+KYk0nFBtNe4u+ajTQMPbBV/p0de9JGDGAvxICBUeVsrZF1QfZ4oYpUXPjww3hLz/1ibuLnu9D4WhRH01ESY/HrDJAV/cRG3n9+zq2+oYsxLkJMqYYGiiazEWfx7QKBgBJ9uHAPhQxSJT5hzmdGlkHT4vOVLYIKSBjlk+klAEPRIFCa39YupvAyhy+oJRQ447r3ooLwVPI7mpOrQETwKnQppXRL4d46mNHANExDZQxgLu4PY74Jp+Oi328PQZ1c/wQAybIRD1Q2pGNEvkTLc5F7SwjCWYpdV43IfOis2BWzAoGBAI1Vl/EIyJ/MtXe4IDx5hTkTUjZxHX5ldwJj1FG2Cdf+dPc/CdB00bQLqFiSHD2KHf8t+7+/MvTpqyzITWFkF0EjXb9wisUdbJd1hGU7NUFWC+mH5O6r5hIpJfmk3JmJmABcscCW81WadjAh9giTL94+VeCfyHb9GCnfPvptkGv6";

    private Signer() {
    }

    /** 固定身份：同一把私钥 + 固定序列号与有效期，产物证书恒定 */
    static Identity createFixedIdentity(String commonName) throws Exception {
        byte[] keyBytes = Der.unbase64(FIXED_KEY_B64);
        PrivateKey key = java.security.KeyFactory.getInstance("RSA")
                .generatePrivate(new java.security.spec.PKCS8EncodedKeySpec(keyBytes));

        BigInteger serial = new BigInteger("57594854000000000001");
        byte[] name = Der.seq(Der.set(Der.seq(Der.oid("2.5.4.3"), Der.utf8(commonName))));

        byte[] spki = spkiOf(key);

        byte[] tbs = Der.seq(
                Der.ctx(0, true, Der.integer(2)),
                Der.integer(serial),
                Der.algId(OID_SHA256_RSA, true),
                name,
                Der.seq(Der.utcTime("260101000000Z"), Der.utcTime("560101000000Z")),
                name,
                spki);

        Signature s = Signature.getInstance("SHA256withRSA");
        s.initSign(key);
        s.update(tbs);
        byte[] sig = s.sign();

        byte[] cert = Der.seq(tbs, Der.algId(OID_SHA256_RSA, true),
                Der.tlv(0x03, Der.cat(new byte[]{0x00}, sig)));

        Identity id = new Identity();
        id.key = key;
        id.certDer = cert;
        id.issuerDer = name;
        id.serial = serial;
        id.subjectName = commonName;
        return id;
    }

    /** 由私钥还原 SubjectPublicKeyInfo（RSAPrivateCrtKey 自带公钥参数） */
    private static byte[] spkiOf(PrivateKey key) throws Exception {
        java.security.interfaces.RSAPrivateCrtKey k =
                (java.security.interfaces.RSAPrivateCrtKey) key;
        byte[] rsaPub = Der.seq(Der.integer(k.getModulus()), Der.integer(k.getPublicExponent()));
        byte[] alg = Der.seq(Der.oid(OID_RSA), Der.tlv(0x05, new byte[0]));
        return Der.seq(alg, Der.tlv(0x03, Der.cat(new byte[]{0x00}, rsaPub)));
    }

    /** 生成 RSA 2048 密钥与自签名证书（有效期 30 年） */
    static Identity createIdentity(String commonName) throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        KeyPair kp = kpg.generateKeyPair();

        BigInteger serial = new BigInteger(64, new java.security.SecureRandom()).abs().add(BigInteger.ONE);
        byte[] name = Der.seq(Der.set(Der.seq(Der.oid("2.5.4.3"), Der.utf8(commonName))));
        String notBefore = utc(new Date(System.currentTimeMillis() - 86400000L));
        String notAfter = utc(new Date(System.currentTimeMillis() + 30L * 365 * 86400000L));

        // 公钥自带的就是 SubjectPublicKeyInfo（X.509），不能再包一层
        byte[] spki = kp.getPublic().getEncoded();

        byte[] tbs = Der.seq(
                Der.ctx(0, true, Der.integer(2)),
                Der.integer(serial),
                Der.algId(OID_SHA256_RSA, true),
                name,
                Der.seq(Der.utcTime(notBefore), Der.utcTime(notAfter)),
                name,
                spki);

        Signature s = Signature.getInstance("SHA256withRSA");
        s.initSign(kp.getPrivate());
        s.update(tbs);
        byte[] sig = s.sign();

        byte[] cert = Der.seq(tbs, Der.algId(OID_SHA256_RSA, true),
                Der.tlv(0x03, Der.cat(new byte[]{0x00}, sig)));

        Identity id = new Identity();
        id.key = kp.getPrivate();
        id.certDer = cert;
        id.issuerDer = name;
        id.serial = serial;
        id.subjectName = commonName;
        return id;
    }

    private static String utc(Date d) {
        SimpleDateFormat f = new SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return f.format(d);
    }

    /** 校验证书能被标准库解析（构建期自检用） */
    static X509Certificate parse(Identity id) throws Exception {
        CertificateFactory cf = CertificateFactory.getInstance("X.509");
        return (X509Certificate) cf.generateCertificate(new java.io.ByteArrayInputStream(id.certDer));
    }

    /** 对 SF 文件内容生成 PKCS#7 分离签名（DER） */
    static byte[] signPkcs7(byte[] content, Identity id) throws Exception {
        byte[] digest = sha256(content);

        byte[] attrContentType = Der.seq(Der.oid(OID_CONTENT_TYPE), Der.set(Der.oid(OID_DATA)));
        byte[] attrMessageDigest = Der.seq(Der.oid(OID_MESSAGE_DIGEST), Der.set(Der.octet(digest)));
        byte[] attrsContent = Der.cat(attrContentType, attrMessageDigest);

        byte[] toSign = Der.tlv(0x31, attrsContent);

        Signature s = Signature.getInstance("SHA256withRSA");
        s.initSign(id.key);
        s.update(toSign);
        byte[] sig = s.sign();

        byte[] signerInfo = Der.seq(
                Der.integer(1),
                Der.seq(id.issuerDer, Der.integer(id.serial)),
                Der.algId(OID_SHA256, true),
                Der.ctx(0, true, attrsContent),
                Der.algId(OID_RSA, true),
                Der.octet(sig));

        byte[] signedData = Der.seq(
                Der.integer(1),
                Der.set(Der.algId(OID_SHA256, true)),
                Der.seq(Der.oid(OID_DATA)),
                Der.ctx(0, true, id.certDer),
                Der.set(signerInfo));

        return Der.seq(Der.oid(OID_SIGNED_DATA), Der.ctx(0, true, signedData));
    }

    static byte[] sha256(byte[] data) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        return md.digest(data);
    }

    private static final char[] B64 =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".toCharArray();

    /** 自带 Base64，避免依赖 android.util.Base64，方便在电脑上验证 */
    static String b64(byte[] data) {
        StringBuilder sb = new StringBuilder((data.length + 2) / 3 * 4);
        int i = 0;
        while (i + 2 < data.length) {
            int v = ((data[i] & 0xFF) << 16) | ((data[i + 1] & 0xFF) << 8) | (data[i + 2] & 0xFF);
            sb.append(B64[(v >> 18) & 0x3F]).append(B64[(v >> 12) & 0x3F])
                    .append(B64[(v >> 6) & 0x3F]).append(B64[v & 0x3F]);
            i += 3;
        }
        int rest = data.length - i;
        if (rest == 1) {
            int v = (data[i] & 0xFF) << 16;
            sb.append(B64[(v >> 18) & 0x3F]).append(B64[(v >> 12) & 0x3F]).append("==");
        } else if (rest == 2) {
            int v = ((data[i] & 0xFF) << 16) | ((data[i + 1] & 0xFF) << 8);
            sb.append(B64[(v >> 18) & 0x3F]).append(B64[(v >> 12) & 0x3F])
                    .append(B64[(v >> 6) & 0x3F]).append('=');
        }
        return sb.toString();
    }

    static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (byte[] p : parts) o.write(p, 0, p.length);
        return o.toByteArray();
    }
}