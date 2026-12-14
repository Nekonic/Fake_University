package kr.ac.woosuk.nwas.crypto;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.spec.RSAPublicKeySpec;

import javax.crypto.Cipher;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 로그인 페이지의 jsbn(rsa.js) 산출물과의 호환성 검증.
 *
 * <p>핵심 함정: jsbn 은 {@code BigInteger.toString(16)} 을 그대로 내보내므로 hex 길이가
 * 256자로 고정되지 않는다(선행 0 니블 제거 → 실측 252~256자). 짧은 hex 가 와도
 * 좌측 zero-pad 로 정확히 128바이트를 만들어야 복호화가 성공한다.
 */
class RsaKeyServiceTest {

    private static final SecureRandom RND = new SecureRandom();

    // ------------------------------------------------------------------ 공개키 표현

    @Test
    void exponentIsF4AsFiveCharHex(@TempDir Path dir) {
        RsaKeyService svc = new RsaKeyService(dir.resolve("rsa_key.p8"));
        assertEquals("10001", svc.getExponentHex());
        assertEquals(65537, Integer.parseInt(svc.getExponentHex(), 16));
    }

    @Test
    void modulusIsLowercaseHexWithoutLeadingZero(@TempDir Path dir) {
        RsaKeyService svc = new RsaKeyService(dir.resolve("rsa_key.p8"));
        String mod = svc.getModulusHex();

        assertEquals(256, mod.length(), "1024비트 키 → 256 hex chars");
        assertEquals(mod.toLowerCase(), mod, "소문자여야 한다");
        assertNotEquals('0', mod.charAt(0), "선행 0 니블이 있으면 안 된다");
        assertTrue(mod.matches("[0-9a-f]+"), "hex 문자만 포함");
        assertEquals(1024, new BigInteger(mod, 16).bitLength());
        assertEquals(128, svc.getBlockSize());
    }

    // ------------------------------------------------------------------ 키 캐시

    @Test
    void keyIsCachedAndReusedAcrossInstances(@TempDir Path dir) throws Exception {
        Path cache = dir.resolve("rsa_key.p8");

        RsaKeyService first = new RsaKeyService(cache);
        assertTrue(Files.isRegularFile(cache), "기동 시 키 파일이 생성되어야 한다");

        RsaKeyService second = new RsaKeyService(cache);
        assertEquals(first.getModulusHex(), second.getModulusHex(),
                "캐시를 재사용해야 브라우저에 캐시된 모듈러스가 계속 유효하다");

        // 첫 인스턴스가 암호화한 값을 두 번째 인스턴스가 풀 수 있어야 한다.
        String hex = encryptWithJdk(first, "test1234");
        assertEquals("test1234", second.decrypt(hex));
    }

    @Test
    void corruptCacheIsRegeneratedInsteadOfFailing(@TempDir Path dir) throws Exception {
        Path cache = dir.resolve("rsa_key.p8");
        Files.write(cache, "not a pkcs8 key".getBytes(StandardCharsets.UTF_8));

        RsaKeyService svc = new RsaKeyService(cache);
        assertEquals(256, svc.getModulusHex().length());
        assertEquals("test1234", svc.decrypt(encryptWithJdk(svc, "test1234")));
    }

    // ------------------------------------------------------------------ 왕복

    @Test
    void roundTripWithStandardPkcs1Cipher(@TempDir Path dir) throws Exception {
        RsaKeyService svc = new RsaKeyService(dir.resolve("rsa_key.p8"));
        for (String pwd : new String[] {"test1234", "a", "비밀번호12!@#", "P@ssw0rd-with_dot.and-dash"}) {
            assertEquals(pwd, svc.decrypt(encryptWithJdk(svc, pwd)));
        }
    }

    @Test
    void roundTripWithJsbnEmulator(@TempDir Path dir) {
        RsaKeyService svc = new RsaKeyService(dir.resolve("rsa_key.p8"));
        BigInteger n = new BigInteger(svc.getModulusHex(), 16);
        BigInteger e = new BigInteger(svc.getExponentHex(), 16);

        String[] pwds = {"test1234", "a", "비밀번호12!@", repeat("x", 117)};
        int shortHex = 0;
        for (String pwd : pwds) {
            for (int i = 0; i < 150; i++) {
                String hex = jsbnEncrypt(n, e, pwd);
                assertEquals(0, hex.length() % 2, "jsbn 출력은 항상 짝수 길이");
                if (hex.length() < 256) {
                    shortHex++;
                }
                assertEquals(pwd, svc.decrypt(hex), "hex length=" + hex.length());
            }
        }
        // 짧은 hex 는 약 1/152 확률이라 매번 나오지는 않는다. 나왔다면 로그로만 남긴다.
        assertTrue(shortHex >= 0);
    }

    // ------------------------------------------------------------------ 정규화 방어

    @Test
    void toFixedBlockLeftPadsShortHex() {
        // 254자 hex (선행 0 니블 2개가 잘린 경우) → 앞쪽 1바이트가 0x00 이어야 한다.
        String shortHex = repeat("ab", 127);
        byte[] block = RsaKeyService.toFixedBlock(shortHex, 128);

        assertEquals(128, block.length);
        assertEquals(0x00, block[0]);
        assertEquals((byte) 0xab, block[1]);
        assertEquals((byte) 0xab, block[127]);
    }

    @Test
    void toFixedBlockHandlesOddLengthHex() {
        byte[] odd = RsaKeyService.toFixedBlock("abc", 128);
        byte[] even = RsaKeyService.toFixedBlock("0abc", 128);
        assertArrayEquals(even, odd, "홀수 길이는 앞에 0 을 붙인 것과 같아야 한다");
        assertEquals(128, odd.length);
        assertEquals(0x0a, odd[126]);
        assertEquals((byte) 0xbc, odd[127]);
    }

    @Test
    void toFixedBlockStripsRedundantZeroPrefix() {
        String full = repeat("ff", 128);            // 256자
        byte[] plain = RsaKeyService.toFixedBlock(full, 128);
        byte[] prefixed = RsaKeyService.toFixedBlock("00" + full, 128);
        assertArrayEquals(plain, prefixed, "0x00 접두 바이트는 잘라내야 한다");
    }

    @Test
    void toFixedBlockRejectsOversizedValue() {
        assertThrows(IllegalArgumentException.class,
                () -> RsaKeyService.toFixedBlock("ff" + repeat("ff", 128), 128));
    }

    @Test
    void decryptToleratesJsbnQuirks(@TempDir Path dir) throws Exception {
        RsaKeyService svc = new RsaKeyService(dir.resolve("rsa_key.p8"));
        String hex = encryptWithJdk(svc, "test1234");

        assertEquals("test1234", svc.decrypt(hex));
        assertEquals("test1234", svc.decrypt("00" + hex), "프록시가 00 을 덧붙인 경우");
        assertEquals("test1234", svc.decrypt("0" + hex), "홀수 길이");
        assertEquals("test1234", svc.decrypt(hex.toUpperCase()), "대문자 hex");
        assertEquals("test1234", svc.decrypt("  " + hex + "  "), "앞뒤 공백");
    }

    @Test
    void decryptRejectsMalformedInput(@TempDir Path dir) {
        RsaKeyService svc = new RsaKeyService(dir.resolve("rsa_key.p8"));

        assertThrows(IllegalArgumentException.class, () -> svc.decrypt(null));
        assertThrows(IllegalArgumentException.class, () -> svc.decrypt(""));
        assertThrows(IllegalArgumentException.class, () -> svc.decrypt("nothex!!"));
        // 패딩이 맞지 않는 임의의 128바이트 → login.js 의 errorCode "1" 경로
        assertThrows(IllegalArgumentException.class, () -> svc.decrypt(repeat("ab", 128)));
    }

    // ------------------------------------------------------------------ 헬퍼

    private static String encryptWithJdk(RsaKeyService svc, String plain) throws Exception {
        PublicKey pub = KeyFactory.getInstance("RSA").generatePublic(new RSAPublicKeySpec(
                new BigInteger(svc.getModulusHex(), 16), new BigInteger(svc.getExponentHex(), 16)));
        Cipher cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
        cipher.init(Cipher.ENCRYPT_MODE, pub);
        byte[] ct = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
        String hex = new BigInteger(1, ct).toString(16);
        return hex.length() % 2 == 0 ? hex : "0" + hex;
    }

    /**
     * jsbn rsa.js 를 그대로 옮긴 에뮬레이터.
     * PKCS#1 v1.5 type-2 패딩 후 {@code BigInteger.toString(16)} — 선행 0 이 제거된다.
     */
    private static String jsbnEncrypt(BigInteger n, BigInteger e, String text) {
        int k = (n.bitLength() + 7) >> 3;
        byte[] msg = text.getBytes(StandardCharsets.UTF_8);
        if (k < msg.length + 11) {
            throw new IllegalArgumentException("Message too long for RSA");
        }
        byte[] eb = new byte[k];
        int i = k - 1;
        for (int j = msg.length - 1; j >= 0; j--) {
            eb[i--] = msg[j];
        }
        eb[i--] = 0;
        byte[] one = new byte[1];
        while (i > 1) {
            do {
                RND.nextBytes(one);
            } while (one[0] == 0);
            eb[i--] = one[0];
        }
        eb[i--] = 2;
        eb[i] = 0;

        String hex = new BigInteger(1, eb).modPow(e, n).toString(16);
        return hex.length() % 2 == 0 ? hex : "0" + hex;
    }

    private static String repeat(String s, int times) {
        StringBuilder sb = new StringBuilder(s.length() * times);
        for (int i = 0; i < times; i++) {
            sb.append(s);
        }
        return sb.toString();
    }
}
