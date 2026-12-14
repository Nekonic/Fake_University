package kr.ac.woosuk.nwas.data;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.CRC32;
import java.util.zip.Deflater;

import org.springframework.stereotype.Repository;

import kr.ac.woosuk.nwas.nexacro.NexacroColumn;

/**
 * 파일 계열(File/ · WsFile/) 엔드포인트용 <b>합성 첨부파일 목록과 더미 바이트</b>.
 *
 * <p>여기서 내려주는 바이트는 전부 <b>메모리에서 생성</b>된다 —
 * {@code propCd} / {@code fileName} / {@code storgeCd} 같은 클라이언트 문자열을 파일시스템 경로로
 * 쓰지 않는다. 원본 서버는 이 값들을 검증하지 않지만(분석 3-“새 취약점을 심지 않기 위한 주의점”),
 * 복제본에서 그대로 경로에 이어붙이면 <b>원본에 없던 경로 탈출을 새로 심는 것</b>이 되기 때문이다.
 * 확장자만 보고 고정 자리표시자(PNG / PDF / TXT / HWP)를 고르며, 그 외 입력은 전부 무시한다.
 *
 * <h3>원본에서 실제로 쓰이는 propCd (수집된 65개 화면 grep 실측 9종)</h3>
 * ExtSspResUpload, ExtSuoCActivityNew, ExtCsrCAbsent, ExtCsrCAplyAbs, ExtCsrCAplyRtn,
 * StdCsrImage, ExtCsrphyScoreStudMng, extCteCLiceIssueReq, extCteGenderReq
 *
 * <p>모든 값은 합성이다 — 실명·실제 학번·연락처·주소는 하나도 없다.
 */
@Repository
public class FileFixtures {

    // ================================================================= 상수

    /** 원본 화면들이 fv_uploadPropCd / fv_uploadCode 에 리터럴로 박아 둔 저장소 코드 9종. */
    public static final List<String> PROP_CODES = Collections.unmodifiableList(Arrays.asList(
            "ExtSspResUpload", "ExtSuoCActivityNew", "ExtCsrCAbsent", "ExtCsrCAplyAbs",
            "ExtCsrCAplyRtn", "StdCsrImage", "ExtCsrphyScoreStudMng",
            "extCteCLiceIssueReq", "extCteGenderReq"));

    /**
     * {@code gfn_uploadWsFile} 이 미리 거르는 확장자 화이트리스트.
     * 서버도 같은 검증을 해야 원본과 동작이 같아진다(comWsFile.xjs.js 실측).
     */
    public static final List<String> UPLOAD_ALLOWED_EXTENSIONS = Collections.unmodifiableList(
            Arrays.asList("jpg", "jpeg", "gif", "png", "bmp"));

    /**
     * 첨부파일 목록 데이터셋 컬럼.
     *
     * <p>원본 파일첨부/다운로드 팝업({@code CMM_PPUP_WS_FUPLOAD} / {@code CMM_PPUP_WS_FDOWN})의
     * xfdl 은 수집되지 않았으므로 이 스키마는 <b>추론</b>이다.
     * {@code gfn_wsDownloadPopup({fileList:[...]})} 가 넘기는 항목 키
     * ({@code propCd} / {@code fileName} / {@code orgName})를 그대로 컬럼으로 삼았다.
     */
    public static final List<NexacroColumn> ATTACHMENT_COLUMNS = Collections.unmodifiableList(
            Arrays.asList(
                    new NexacroColumn("rowCheck", "STRING", 32),
                    new NexacroColumn("rowListNum", "BIGDECIMAL", 8),
                    new NexacroColumn("propCd", "STRING", 32),
                    new NexacroColumn("fileName", "STRING", 256),
                    new NexacroColumn("orgName", "STRING", 256),
                    new NexacroColumn("fileSize", "BIGDECIMAL", 16),
                    new NexacroColumn("fileExplan", "STRING", 256),
                    new NexacroColumn("regDthr", "STRING", 32),
                    new NexacroColumn("regUserId", "STRING", 32)));

    // ================================================================= 첨부파일 목록

    /**
     * propCd 별 합성 첨부파일 목록.
     *
     * <p>저장소마다 목록이 조금씩 다른 것처럼 보이도록 propCd 해시로 개수만 흔든다.
     * 실제 파일은 존재하지 않으며 다운로드 시 확장자에 맞는 자리표시자 바이트가 나간다.
     */
    public List<Map<String, Object>> attachments(String propCd) {
        String prop = (propCd == null || propCd.trim().isEmpty()) ? "ExtSspResUpload" : propCd.trim();
        String[][] seed = {
                {"공간사용신청서.hwp", "공간사용신청서 양식"},
                {"신청서_스캔본.pdf", "서명 후 스캔한 신청서"},
                {"증빙사진.png", "현장 사진"},
                {"안내문.txt", "제출 안내"},
        };
        int count = 2 + Math.abs(prop.hashCode() % 3);   // 2~4건
        List<Map<String, Object>> rows = new ArrayList<>(count);
        for (int i = 0; i < count && i < seed.length; i++) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("rowCheck", "0");
            row.put("rowListNum", String.valueOf(i + 1));
            row.put("propCd", prop);
            // 저장명은 원본과 동일하게 UUID(하이픈 제거) + 확장자 형태. 여기서는 결정적 합성값.
            row.put("fileName", syntheticStoredName(prop, i, seed[i][0]));
            row.put("orgName", seed[i][0]);
            row.put("fileSize", String.valueOf(placeholderFor(seed[i][0]).length));
            row.put("fileExplan", seed[i][1]);
            row.put("regDthr", "20260301090000");
            row.put("regUserId", FixtureRepository.DEMO_STUDENT_NO);
            rows.add(row);
        }
        return rows;
    }

    /** UUID 처럼 보이는 32자리 hex + 확장자. 같은 입력이면 항상 같은 값이라 테스트가 안정적이다. */
    private static String syntheticStoredName(String propCd, int index, String orgName) {
        long h = 0x9E3779B97F4A7C15L;
        String base = propCd + "#" + index + "#" + orgName;
        for (int i = 0; i < base.length(); i++) {
            h = h * 0x100000001B3L ^ base.charAt(i);
        }
        StringBuilder sb = new StringBuilder(32);
        for (int i = 0; i < 4; i++) {
            sb.append(String.format(Locale.ROOT, "%08x", (int) (h >>> (i * 16)) ^ (i * 0x5bd1e995)));
        }
        String ext = extensionOf(orgName);
        return sb.substring(0, 32) + (ext.isEmpty() ? "" : "." + ext);
    }

    // ================================================================= 확장자 · MIME

    /** 소문자 확장자. 점이 없으면 빈 문자열. 경로 조작에는 절대 쓰지 않는다(표시/분기 전용). */
    public static String extensionOf(String fileName) {
        if (fileName == null) {
            return "";
        }
        String n = fileName.trim();
        int dot = n.lastIndexOf('.');
        if (dot < 0 || dot == n.length() - 1) {
            return "";
        }
        return n.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    public static boolean isImageExtension(String ext) {
        return "jpg".equals(ext) || "jpeg".equals(ext) || "png".equals(ext)
                || "gif".equals(ext) || "bmp".equals(ext) || "ico".equals(ext);
    }

    /**
     * 확장자 → Content-Type.
     *
     * <p>{@code WsFile/imageView.do} 는 XHR 이 아니라 {@code comp.set_image("URL('...')")} 로
     * 브라우저가 직접 로드하므로 <b>실제 image/* 타입이 필요</b>하다.
     * {@code pdfView.do} 는 Previewer iframe 이 여는 경로라 {@code application/pdf} 여야 한다.
     */
    public static String contentTypeFor(String fileName) {
        String ext = extensionOf(fileName);
        switch (ext) {
            case "png":  return "image/png";
            case "jpg":
            case "jpeg": return "image/jpeg";
            case "gif":  return "image/gif";
            case "bmp":  return "image/bmp";
            case "ico":  return "image/x-icon";
            case "pdf":  return "application/pdf";
            case "txt":  return "text/plain;charset=UTF-8";
            case "csv":  return "text/csv;charset=UTF-8";
            case "hwp":  return "application/x-hwp";
            case "xlsx": return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
            case "xls":  return "application/vnd.ms-excel";
            default:     return "application/octet-stream";
        }
    }

    /**
     * 파일명(확장자)만 보고 고르는 자리표시자 바이트.
     *
     * <p>이미지 계열 → 작은 PNG, pdf → 1페이지 PDF, 그 외 → UTF-8 텍스트.
     * jpg/gif/bmp 를 요청해도 PNG 바이트가 나가는데, 브라우저는 매직넘버로 디코딩하므로
     * {@code imageView.do} 는 정상적으로 보인다(확장자와 실제 포맷이 다를 뿐).
     */
    public static byte[] placeholderFor(String fileName) {
        String ext = extensionOf(fileName);
        if (isImageExtension(ext)) {
            return placeholderPng();
        }
        if ("pdf".equals(ext)) {
            return placeholderPdf();
        }
        if ("hwp".equals(ext)) {
            return placeholderHwp(fileName);
        }
        return placeholderText(fileName);
    }

    // ================================================================= 더미 바이트

    private static final String TEXT_BANNER =
            "우석대학교 통합정보시스템 복제본 (내부망 CTF 실습 환경)\n"
                    + "이 파일은 서버가 즉석에서 만든 합성 자리표시자입니다.\n"
                    + "실제 첨부파일은 저장되지 않으며 개인정보도 포함되어 있지 않습니다.\n";

    /** UTF-8 텍스트 자리표시자. */
    public static byte[] placeholderText(String fileName) {
        String name = (fileName == null || fileName.trim().isEmpty()) ? "(이름 없음)" : fileName.trim();
        String body = TEXT_BANNER + "\n요청 파일명: " + name + "\n";
        return body.getBytes(StandardCharsets.UTF_8);
    }

    /**
     * HWP 자리표시자.
     *
     * <p>유효한 HWP(CFBF) 문서를 라이브러리 없이 만들 수는 없다. 클라이언트
     * ({@code nexacro.ExtFileDownload})는 응답 바이트를 그대로 저장할 뿐 내용을 해석하지 않으므로
     * 텍스트 자리표시자로 충분하다. 실제 한글 문서가 필요하면 별도 픽스처 파일을 붙여야 한다.
     */
    public static byte[] placeholderHwp(String fileName) {
        String name = (fileName == null || fileName.trim().isEmpty()) ? "(이름 없음)" : fileName.trim();
        String body = TEXT_BANNER
                + "\n요청 파일명: " + name + "\n"
                + "(HWP 자리표시자 — 실제 한글 문서 형식이 아닙니다)\n";
        return body.getBytes(StandardCharsets.UTF_8);
    }

    private static volatile byte[] cachedPng;
    private static volatile byte[] cachedPdf;

    /** 240x120 체크무늬 PNG. 외부 라이브러리·AWT 없이 직접 인코딩한다(헤드리스 안전). */
    public static byte[] placeholderPng() {
        byte[] png = cachedPng;
        if (png == null) {
            synchronized (FileFixtures.class) {
                png = cachedPng;
                if (png == null) {
                    png = buildPng(240, 120);
                    cachedPng = png;
                }
            }
        }
        return png.clone();
    }

    /** 1페이지 A4 PDF. 오프셋을 직접 계산해 xref 를 만든다. */
    public static byte[] placeholderPdf() {
        byte[] pdf = cachedPdf;
        if (pdf == null) {
            synchronized (FileFixtures.class) {
                pdf = cachedPdf;
                if (pdf == null) {
                    pdf = buildPdf();
                    cachedPdf = pdf;
                }
            }
        }
        return pdf.clone();
    }

    // --- PNG 인코더 ---------------------------------------------------------

    private static byte[] buildPng(int width, int height) {
        int stride = 1 + width * 3;                    // 스캔라인 앞의 필터 바이트 1개
        byte[] raw = new byte[stride * height];
        for (int y = 0; y < height; y++) {
            int base = y * stride;
            raw[base] = 0;                             // filter: None
            for (int x = 0; x < width; x++) {
                boolean dark = (((x / 20) + (y / 20)) & 1) == 0;
                int r = dark ? 0x33 : 0xE8;
                int g = dark ? 0x4A : 0xEE;
                int b = dark ? 0x7A : 0xF5;
                int p = base + 1 + x * 3;
                raw[p] = (byte) r;
                raw[p + 1] = (byte) g;
                raw[p + 2] = (byte) b;
            }
        }

        byte[] compressed = deflate(raw);

        ByteArrayOutputStream out = new ByteArrayOutputStream(compressed.length + 128);
        // PNG 시그니처
        writeBytes(out, new byte[]{(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'});

        ByteArrayOutputStream ihdr = new ByteArrayOutputStream(13);
        writeInt(ihdr, width);
        writeInt(ihdr, height);
        ihdr.write(8);    // bit depth
        ihdr.write(2);    // color type: truecolor RGB
        ihdr.write(0);    // compression
        ihdr.write(0);    // filter
        ihdr.write(0);    // interlace
        writeChunk(out, "IHDR", ihdr.toByteArray());
        writeChunk(out, "IDAT", compressed);
        writeChunk(out, "IEND", new byte[0]);
        return out.toByteArray();
    }

    private static void writeChunk(ByteArrayOutputStream out, String type, byte[] data) {
        writeInt(out, data.length);
        byte[] typeBytes = type.getBytes(StandardCharsets.US_ASCII);
        writeBytes(out, typeBytes);
        writeBytes(out, data);
        CRC32 crc = new CRC32();
        crc.update(typeBytes, 0, typeBytes.length);
        crc.update(data, 0, data.length);
        writeInt(out, (int) crc.getValue());
    }

    private static void writeInt(ByteArrayOutputStream out, int v) {
        out.write((v >>> 24) & 0xFF);
        out.write((v >>> 16) & 0xFF);
        out.write((v >>> 8) & 0xFF);
        out.write(v & 0xFF);
    }

    private static void writeBytes(ByteArrayOutputStream out, byte[] b) {
        out.write(b, 0, b.length);
    }

    /** zlib(deflate) 압축. PNG IDAT 는 zlib 래퍼가 필요하므로 nowrap=false. */
    private static byte[] deflate(byte[] raw) {
        Deflater deflater = new Deflater(Deflater.BEST_SPEED);
        try {
            deflater.setInput(raw);
            deflater.finish();
            ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(64, raw.length / 4));
            byte[] buf = new byte[8192];
            while (!deflater.finished()) {
                int n = deflater.deflate(buf);
                if (n <= 0) {
                    break;
                }
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } finally {
            deflater.end();
        }
    }

    // --- PDF 생성기 ---------------------------------------------------------

    /**
     * 최소 PDF 1.4 문서.
     *
     * <p>본문은 WinAnsi 로 표현 가능한 ASCII 만 쓴다 — 한글을 넣으려면 폰트를 임베드해야 하는데
     * 자리표시자에 그만한 바이트를 실을 이유가 없다.
     */
    private static byte[] buildPdf() {
        String[] lines = {
                "NWAS replica - synthetic placeholder document",
                "",
                "This PDF was generated in memory by the lab server.",
                "No real document, no personal data.",
        };

        StringBuilder content = new StringBuilder();
        content.append("BT\n/F1 14 Tf\n72 760 Td\n16 TL\n");
        for (String line : lines) {
            content.append('(').append(escapePdfText(line)).append(") Tj\nT*\n");
        }
        content.append("ET\n");
        byte[] stream = content.toString().getBytes(StandardCharsets.US_ASCII);

        List<String> objects = new ArrayList<>();
        objects.add("<< /Type /Catalog /Pages 2 0 R >>");
        objects.add("<< /Type /Pages /Kids [3 0 R] /Count 1 >>");
        objects.add("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] "
                + "/Resources << /Font << /F1 5 0 R >> >> /Contents 4 0 R >>");
        objects.add("<< /Length " + stream.length + " >>\nstream\n"
                + new String(stream, StandardCharsets.US_ASCII) + "\nendstream");
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>");

        ByteArrayOutputStream out = new ByteArrayOutputStream(1024 + stream.length);
        byte[] header = "%PDF-1.4\n%âãÏÓ\n".getBytes(StandardCharsets.ISO_8859_1);
        out.write(header, 0, header.length);

        int[] offsets = new int[objects.size() + 1];
        for (int i = 0; i < objects.size(); i++) {
            offsets[i + 1] = out.size();
            byte[] body = ((i + 1) + " 0 obj\n" + objects.get(i) + "\nendobj\n")
                    .getBytes(StandardCharsets.ISO_8859_1);
            out.write(body, 0, body.length);
        }

        int xrefStart = out.size();
        StringBuilder xref = new StringBuilder();
        xref.append("xref\n0 ").append(objects.size() + 1).append('\n');
        xref.append("0000000000 65535 f \n");
        for (int i = 1; i <= objects.size(); i++) {
            xref.append(String.format(Locale.ROOT, "%010d 00000 n \n", offsets[i]));
        }
        xref.append("trailer\n<< /Size ").append(objects.size() + 1).append(" /Root 1 0 R >>\n");
        xref.append("startxref\n").append(xrefStart).append("\n%%EOF\n");
        byte[] tail = xref.toString().getBytes(StandardCharsets.ISO_8859_1);
        out.write(tail, 0, tail.length);
        return out.toByteArray();
    }

    private static String escapePdfText(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '(' || c == ')' || c == '\\') {
                sb.append('\\');
            }
            sb.append(c > 0x7E ? '?' : c);
        }
        return sb.toString();
    }
}
