package kr.ac.woosuk.nwas.nexacro;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * {@link NexacroResponse} → Nexacro Dataset XML 직렬화기.
 *
 * <h3>왜 여기서 문법이 아니라 "바이트"가 중요한가</h3>
 * 원본 런타임은 응답 XML 을 DOM 으로 읽지 않는다.
 * {@code nexacro.TransactionItem} 생성자가 {@code this._check_responseXML = false} 로 고정하므로
 * 항상 {@code __deserializeXMLFromStr} — {@code indexOf} 기반 <b>문자열 스캐너</b> — 가 돈다.
 * 아래 항목들은 "권장 스타일"이 아니라 <b>프로토콜</b>이며, 어기면 데이터가 조용히 사라지거나
 * {@code ErrorCode=-1 "invalid nexacro communication format"} 이 된다.
 *
 * <ol>
 *   <li>{@code data.substr(0,10).toLowerCase().indexOf("<?xml") < 0} 이면 즉시 -1.
 *       → XML 선언이 문서 맨 앞(오프셋 0)에 있어야 한다. 선행 공백·BOM 금지.</li>
 *   <li>{@code _getXMLTagData(head, 0, "<Parameters>", "</Parameters>")} — <b>리터럴</b> {@code <Parameters>}.
 *       속성을 붙이거나 {@code <Parameters />} 로 쓰면 파라미터가 하나도 안 읽히고
 *       ErrorCode 는 기본값 0(성공)이 된다.</li>
 *   <li>head 는 {@code data.indexOf("<Dataset ")} 앞부분이다.
 *       → <b>{@code <Parameters>} 블록이 첫 Dataset 보다 반드시 앞에 와야 한다.</b></li>
 *   <li>{@code "<Parameter "} / {@code "<Dataset "} / {@code "<Col "} — 태그명 <b>뒤 공백 필수</b>.
 *       {@code <Parameter>} (속성 없음) 형태는 매칭되지 않는다.</li>
 *   <li>{@code _getXMLTagData4(d, f, "<Column ")} 는 {@code indexOf("/>")} 로만 끝을 찾는다.
 *       → {@code <Column ... />} <b>자기닫기 필수</b>. {@code <Column></Column>} 로 쓰면
 *       컬럼이 0개로 파싱되어 모든 {@code <Col>} 값이 버려진다.</li>
 *   <li>{@code body.indexOf("<Rows>")} — <b>리터럴</b> {@code <Rows>}. 빈 데이터셋도 {@code <Rows></Rows>}.</li>
 *   <li>{@code <Col>} 내용은 <b>trim 하지 않는다</b>. Col 내부는 절대 줄바꿈/들여쓰기 금지, 값은 한 줄 인라인.</li>
 *   <li>스캐너이므로 값 안의 {@code < > &} 를 이스케이프하지 않으면 문서 구조가 붕괴한다
 *       (값에 {@code </Col>} 나 {@code </Dataset>} 문자열이 들어가면 파서가 통째로 어긋난다).</li>
 *   <li>NULL 은 {@code <Col>} 요소 자체를 생략, 빈 문자열은 {@code <Col id="x" />}.
 *       {@code _loadRecordFromXMLStr} 이 행 배열을 {@code new Array(colcount)} 로 만들고
 *       존재하는 {@code <Col>} 만 채우기 때문이다.</li>
 * </ol>
 *
 * <h3>이스케이프</h3>
 * 원본 서버(JEUS 측 Nexacro Java 라이브러리)는 공백을 {@code &#32;}, 작은따옴표를 {@code &apos;} 로
 * 인코딩해 내보냈다. 클라이언트 디코더 {@code nexacro._decodeXml} 는
 * {@code /&#[0-9]+;|&[a-z]+;/g} 로 {@code &#N;} 과 {@code amp/quot/apos/lt/gt} 만 해석하고
 * <b>그 외 이름 엔티티는 빈 문자열로 삭제</b>한다({@code &nbsp;} 를 쓰면 글자가 사라진다).
 * 그러므로 {@link EscapeMode#SERVER}(기본)는 원본 바이트를 그대로 재현하고,
 * {@link EscapeMode#MINIMAL}은 {@code & < > " '} 만 처리한다. 둘 다 클라이언트에서 동일하게 복원된다.
 *
 * <p>이스케이프는 원본 {@code _saveXML} 과 동일하게 <b>STRING/variant 컬럼 값에만</b>
 * 전체 규칙(공백·개행·탭 포함)을 적용한다. INT/DECIMAL/DATE 등은 원문 그대로 나가야 하므로
 * 구조 붕괴만 막는 최소 이스케이프({@code & < > " '})만 건다 — 실제 수치·날짜 값에는 이 문자들이
 * 없으므로 결과 바이트는 원본과 동일하다.
 */
public final class NexacroXmlWriter {

    /** 원본 ADL/응답의 루트 네임스페이스. */
    public static final String NAMESPACE = "http://www.nexacroplatform.com/platform/dataset";

    /** 응답 Content-Type. charset 을 반드시 UTF-8 로 명시해야 한글이 깨지지 않는다. */
    public static final MediaType CONTENT_TYPE =
            new MediaType("text", "xml", StandardCharsets.UTF_8);

    /** 이스케이프 강도. */
    public enum EscapeMode {
        /**
         * 원본 서버 재현. {@code & < > " '} + 공백({@code &#32;}) + CR/LF/TAB.
         * 작은따옴표는 원본 서버가 쓴 {@code &apos;} 를 쓴다.
         */
        SERVER,
        /** 최소한. {@code & < > " '} 만. 공백·개행은 원문 유지. */
        MINIMAL
    }

    /** _pDataset._TABS 와 동일한 들여쓰기. */
    private static final String[] TABS = {
            "", "\t", "\t\t", "\t\t\t", "\t\t\t\t", "\t\t\t\t\t", "\t\t\t\t\t\t"
    };

    private static final DateTimeFormatter FMT_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DateTimeFormatter FMT_TIME = DateTimeFormatter.ofPattern("HHmmssSSS");
    private static final DateTimeFormatter FMT_DATETIME =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

    private static volatile EscapeMode defaultEscapeMode = EscapeMode.SERVER;

    private NexacroXmlWriter() {
    }

    /** 전역 기본 이스케이프 모드. 기본값 {@link EscapeMode#SERVER}(원본 서버 재현). */
    public static EscapeMode getDefaultEscapeMode() {
        return defaultEscapeMode;
    }

    public static void setDefaultEscapeMode(EscapeMode mode) {
        defaultEscapeMode = (mode == null) ? EscapeMode.SERVER : mode;
    }

    /** 완성된 XML 문자열. */
    public static String write(NexacroResponse res) {
        return write(res, defaultEscapeMode);
    }

    public static String write(NexacroResponse res, EscapeMode mode) {
        if (res == null) {
            res = NexacroResponse.error(NexacroResponse.ERROR_PROTOCOL, "Stream Data is null!");
        }
        EscapeMode esc = (mode == null) ? defaultEscapeMode : mode;

        StringBuilder sb = new StringBuilder(estimateSize(res));

        // 1) XML 선언은 반드시 오프셋 0. 선행 공백·BOM 금지 (substr(0,10) 검사).
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        sb.append("<Root xmlns=\"").append(NAMESPACE).append("\">\n");

        // 2) <Parameters> 는 반드시 첫 <Dataset  보다 앞에.
        writeParameters(sb, res, esc);

        for (NexacroDataset ds : res.getDatasets()) {
            writeDataset(sb, ds, esc);
        }

        sb.append("</Root>");
        return sb.toString();
    }

    /** text/xml; charset=UTF-8 로 감싼 응답. */
    public static ResponseEntity<String> toEntity(NexacroResponse r) {
        return toEntity(r, defaultEscapeMode);
    }

    public static ResponseEntity<String> toEntity(NexacroResponse r, EscapeMode mode) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(CONTENT_TYPE);
        return new ResponseEntity<>(write(r, mode), headers, org.springframework.http.HttpStatus.OK);
    }

    // --- 내부 ------------------------------------------------------------------

    private static void writeParameters(StringBuilder sb, NexacroResponse res, EscapeMode esc) {
        sb.append(TABS[1]).append("<Parameters>\n");

        // ErrorCode 는 parseInt(text)|0 으로 읽히고, 값이 없으면 조용히 0(성공)이 된다.
        // 항상 명시적으로 쓴다.
        sb.append(TABS[2]).append("<Parameter id=\"ErrorCode\" type=\"int\">")
                .append(res.getErrorCode()).append("</Parameter>\n");

        String msg = res.getErrorMsg();
        sb.append(TABS[2]).append("<Parameter id=\"ErrorMsg\" type=\"string\">")
                .append(escape(msg == null ? "" : msg, esc)).append("</Parameter>\n");

        for (Map.Entry<String, String[]> e : res.getParams().entrySet()) {
            String[] tv = e.getValue();
            String type = tv[0];
            String value = tv[1];
            sb.append(TABS[2]).append("<Parameter id=\"").append(escapeAttr(e.getKey()))
                    .append("\" type=\"").append(escapeAttr(type)).append("\">")
                    .append(value == null ? "" : escape(value, esc))
                    .append("</Parameter>\n");
        }

        sb.append(TABS[1]).append("</Parameters>\n");
    }

    private static void writeDataset(StringBuilder sb, NexacroDataset ds, EscapeMode esc) {
        List<NexacroColumn> cols = ds.getColumns();

        sb.append(TABS[1]).append("<Dataset id=\"").append(escapeAttr(ds.getId())).append("\">\n");

        // ColumnInfo — <Column ... /> 자기닫기 필수 (_getXMLTagData4 가 "/>" 로만 끝을 찾는다).
        sb.append(TABS[2]).append("<ColumnInfo>\n");
        for (NexacroColumn c : cols) {
            sb.append(TABS[3])
                    .append("<Column id=\"").append(escapeAttr(c.getId()))
                    .append("\" type=\"").append(escapeAttr(c.getType()))
                    .append("\" size=\"").append(c.getSize())
                    .append("\" />\n");
        }
        sb.append(TABS[2]).append("</ColumnInfo>\n");

        // Rows — 리터럴 <Rows>. 행이 없어도 <Rows></Rows> 를 쓴다.
        sb.append(TABS[2]).append("<Rows>\n");
        for (Map<String, Object> row : ds.getRows()) {
            sb.append(TABS[3]).append("<Row>\n");
            for (NexacroColumn c : cols) {
                Object raw = row.get(c.getId());
                if (raw == null) {
                    // NULL → <Col> 요소 자체를 생략. 클라이언트에서 undefined 가 된다.
                    continue;
                }
                String text = format(raw, c);
                if (text == null) {
                    continue;
                }
                if (text.isEmpty()) {
                    // 빈 문자열 → 자기닫기. 클라이언트에서 "" 가 된다.
                    sb.append(TABS[4]).append("<Col id=\"").append(escapeAttr(c.getId()))
                            .append("\" />\n");
                } else {
                    // Col 내부는 절대 pretty-print 금지 — 내용이 trim 되지 않는다.
                    sb.append(TABS[4]).append("<Col id=\"").append(escapeAttr(c.getId()))
                            .append("\">")
                            .append(c.isTextType() ? escape(text, esc) : escapeMinimal(text))
                            .append("</Col>\n");
                }
            }
            sb.append(TABS[3]).append("</Row>\n");
        }
        sb.append(TABS[2]).append("</Rows>\n");

        sb.append(TABS[1]).append("</Dataset>\n");
    }

    /** 컬럼 타입에 맞춰 값을 Nexacro 텍스트 표현으로 바꾼다. null 을 돌려주면 Col 이 생략된다. */
    static String format(Object raw, NexacroColumn col) {
        if (raw == null) {
            return null;
        }
        if (raw instanceof String) {
            return (String) raw;
        }
        if (raw instanceof BigDecimal) {
            // 지수 표기(1E+3)가 나가면 클라이언트 Decimal 파싱이 어긋난다.
            return ((BigDecimal) raw).toPlainString();
        }
        if (raw instanceof Number || raw instanceof Boolean || raw instanceof Character) {
            return String.valueOf(raw);
        }
        if (raw instanceof LocalDate) {
            return ((LocalDate) raw).format(FMT_DATE);
        }
        if (raw instanceof LocalTime) {
            return ((LocalTime) raw).format(FMT_TIME);
        }
        if (raw instanceof LocalDateTime) {
            LocalDateTime dt = (LocalDateTime) raw;
            return dt.format(formatterFor(col));
        }
        if (raw instanceof Date) {
            LocalDateTime dt = LocalDateTime.ofInstant(((Date) raw).toInstant(),
                    ZoneId.systemDefault());
            return dt.format(formatterFor(col));
        }
        return String.valueOf(raw);
    }

    private static DateTimeFormatter formatterFor(NexacroColumn col) {
        switch (col.getNtype()) {
            case NexacroColumn.NTYPE_DATE:
                return FMT_DATE;
            case NexacroColumn.NTYPE_TIME:
                return FMT_TIME;
            default:
                return FMT_DATETIME;
        }
    }

    /**
     * 값 이스케이프. SERVER 모드는 원본 서버가 내보낸 바이트를 그대로 재현한다
     * (공백 → {@code &#32;}, 작은따옴표 → {@code &apos;}).
     */
    public static String escape(String v, EscapeMode mode) {
        if (v == null) {
            return "";
        }
        if (mode == EscapeMode.MINIMAL) {
            return escapeMinimal(v);
        }
        int n = v.length();
        StringBuilder sb = null;
        for (int i = 0; i < n; i++) {
            char ch = v.charAt(i);
            String rep;
            switch (ch) {
                case '&':  rep = "&amp;";  break;
                case '<':  rep = "&lt;";   break;
                case '>':  rep = "&gt;";   break;
                case '"':  rep = "&quot;"; break;
                case '\'': rep = "&apos;"; break;
                case ' ':  rep = "&#32;";  break;
                case '\r': rep = "&#13;";  break;
                case '\n': rep = "&#10;";  break;
                case '\t': rep = "&#9;";   break;
                default:   rep = null;     break;
            }
            if (rep == null) {
                if (sb != null) {
                    sb.append(ch);
                }
            } else {
                if (sb == null) {
                    sb = new StringBuilder(n + 16).append(v, 0, i);
                }
                sb.append(rep);
            }
        }
        return (sb == null) ? v : sb.toString();
    }

    /**
     * 구조 붕괴만 막는 최소 이스케이프: {@code & < > " '}.
     * 숫자/날짜 컬럼 값에 쓰인다 (원본은 이 타입에 이스케이프를 걸지 않지만,
     * 실제 값에 해당 문자가 없으므로 결과 바이트는 같다).
     */
    public static String escapeMinimal(String v) {
        if (v == null) {
            return "";
        }
        int n = v.length();
        StringBuilder sb = null;
        for (int i = 0; i < n; i++) {
            char ch = v.charAt(i);
            String rep;
            switch (ch) {
                case '&':  rep = "&amp;";  break;
                case '<':  rep = "&lt;";   break;
                case '>':  rep = "&gt;";   break;
                case '"':  rep = "&quot;"; break;
                case '\'': rep = "&apos;"; break;
                default:   rep = null;     break;
            }
            if (rep == null) {
                if (sb != null) {
                    sb.append(ch);
                }
            } else {
                if (sb == null) {
                    sb = new StringBuilder(n + 16).append(v, 0, i);
                }
                sb.append(rep);
            }
        }
        return (sb == null) ? v : sb.toString();
    }

    /**
     * 속성값(id, type) 이스케이프.
     * 원본 파서 {@code _getXMLAttributeID} 는 {@code id="} 다음 첫 {@code "} 까지를 값으로 잘라내므로
     * 큰따옴표만 새어 나가도 파싱이 어긋난다.
     */
    static String escapeAttr(String v) {
        return escapeMinimal(v);
    }

    /**
     * StringBuilder 초기 용량 힌트. selectMain.do 는 원본이 10.7MB 라 재할당 비용이 크다.
     * 셀당 약 28바이트({@code \t\t\t\t<Col id="xxx">v</Col>\n}) 로 잡는다.
     */
    private static int estimateSize(NexacroResponse res) {
        long est = 256L;
        for (NexacroDataset ds : res.getDatasets()) {
            int cols = ds.getColumns().size();
            est += 64L + cols * 64L;                   // Dataset 헤더 + ColumnInfo
            est += (long) ds.getRowCount() * (24L + cols * 28L);
        }
        return (int) Math.min(est, 64L * 1024 * 1024);
    }
}
