package kr.ac.woosuk.nwas.nexacro;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 요청 본문(Nexacro Dataset XML) → 입력 데이터셋 파싱기.
 *
 * <p>클라이언트 {@code _pTransactionItem.__serializeXML} 이 만드는 본문을 읽는다:
 * <pre>{@code
 * <?xml version="1.0" encoding="UTF-8"?>
 * <Root xmlns="http://www.nexacroplatform.com/platform/dataset">
 *   <Parameters>
 *     <Parameter id="isMobile">N</Parameter>
 *     <Parameter id="__PRGM_ID__" />
 *   </Parameters>
 *   <Dataset id="ds_cond_0">
 *     <ColumnInfo><Column id="yyyy" type="STRING" size="4" /></ColumnInfo>
 *     <Rows><Row><Col id="yyyy">2026</Col></Row></Rows>
 *   </Dataset>
 * </Root>
 * }</pre>
 *
 * <h3>알아야 할 요청측 특성</h3>
 * <ul>
 *   <li>요청의 {@code <Parameter>} 에는 <b>type 속성이 없다</b> (응답에만 서버가 붙인다).</li>
 *   <li>값이 빈 문자열이면 {@code <Parameter id="X" />} 자기닫기로 온다. 두 형태 모두 처리한다.</li>
 *   <li>파라미터도 데이터셋도 없으면 본문이 <b>완전한 빈 문자열</b>이고 메서드도 GET 이 된다.
 *       (예: {@code Iject.transaction} 경유의 {@code main/logout.do}).
 *       그래서 {@code null}/빈 본문은 예외가 아니라 빈 결과를 돌려준다.</li>
 *   <li>args 값의 <b>공백만</b> 리터럴 {@code %20} 으로 치환되어 온다
 *       ({@code ComService.doAction} 의 {@code _z.replace(/ /g,'%20')}).
 *       클라이언트가 다시 디코딩하지 않으므로 <b>서버가 풀어야</b> 원문이 복원된다.
 *       → {@link #decodePercent(String)} 사용. {@code +} 는 공백이 아니므로 건드리지 않는다.</li>
 *   <li>저장 트랜잭션이면 {@code <Row type="insert|update|delete">} 가 붙고,
 *       update 행은 {@code <OrgRow>} 를 자식으로 갖는다. {@link #read} 는 {@code <OrgRow>} 안의
 *       {@code <Col>} 을 <b>제외</b>하고 현재 값만 돌려준다 (원본 파서와 동일).</li>
 * </ul>
 *
 * <h3>NULL 과 빈 문자열</h3>
 * {@code <Col>} 요소가 <b>없으면</b> 결과 Map 에 <b>키 자체가 없다</b>(= null).
 * {@code <Col id="x" />} 는 키가 있고 값이 {@code ""} 다. 이 구분이 그대로 유지된다.
 *
 * <h3>XXE 방어</h3>
 * 이건 원본 재현 대상이 아니라 <b>우리 코드의 기본 안전장치</b>다.
 * DOCTYPE 선언 자체를 거부하고({@code disallow-doctype-decl}), 외부 일반/파라미터 엔티티와
 * 외부 DTD 로드를 모두 끄고, XInclude 와 엔티티 확장도 끈다. secure-processing 도 켠다.
 * DOCTYPE 이 들어오면 {@link IllegalArgumentException} 을 던진다.
 *
 * <p>호출부(컨트롤러)는 {@link IllegalArgumentException} 을 잡아
 * {@code NexacroResponse.error(-1, "invalid nexacro communication format")} 으로 응답하면 된다.
 */
public final class NexacroXmlReader {

    private NexacroXmlReader() {
    }

    // --- 계약 API ---------------------------------------------------------------

    /**
     * 본문에서 모든 입력 데이터셋을 뽑는다.
     *
     * @return {@code {datasetId: [ {colId: value}, ... ]}}. 입력 순서 보존.
     *         본문이 null/빈 문자열이면 빈 Map.
     * @throws IllegalArgumentException XML 이 깨졌거나 DOCTYPE 이 들어 있을 때
     */
    public static Map<String, List<Map<String, String>>> read(String body) {
        Map<String, List<Map<String, String>>> out = new LinkedHashMap<>();
        Document doc = parse(body);
        if (doc == null) {
            return out;
        }
        NodeList datasets = doc.getElementsByTagName("Dataset");
        for (int i = 0; i < datasets.getLength(); i++) {
            Element ds = (Element) datasets.item(i);
            String id = ds.getAttribute("id");
            if (id == null || id.isEmpty()) {
                continue;
            }
            List<Map<String, String>> rows = out.computeIfAbsent(id, k -> new ArrayList<>());
            for (Element row : childElements(ds, "Rows")) {
                for (Element r : childElements(row, "Row")) {
                    rows.add(readRow(r));
                }
            }
        }
        return out;
    }

    /**
     * {@link #read} 결과에서 특정 데이터셋의 첫 행을 꺼낸다.
     *
     * @return 데이터셋이 없거나 행이 없으면 <b>빈 Map</b> (null 아님).
     */
    public static Map<String, String> firstRow(Map<String, List<Map<String, String>>> in,
                                               String dsId) {
        if (in == null || dsId == null) {
            return Collections.emptyMap();
        }
        List<Map<String, String>> rows = in.get(dsId);
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, String> first = rows.get(0);
        return (first == null) ? Collections.emptyMap() : first;
    }

    // --- 부가 API (계약 확장, 컨트롤러 편의용) --------------------------------------

    /**
     * {@code <Parameters>} 블록의 파라미터를 읽는다.
     * {@code __PRGM_ID__}, {@code __PRGM_URL__}, {@code __CHK_SESSION__} 과
     * 화면이 보낸 args(예: {@code isMobile}, {@code menuSeq}, {@code _NEXA_SVC_0_})가 여기 들어 있다.
     *
     * <p>값은 XML 디코딩만 되어 있고 {@code %20} 은 그대로다.
     * 공백을 복원하려면 {@link #decodePercent(String)} 를 한 번 더 태워라.
     *
     * @return {@code {paramId: value}}. 자기닫기 파라미터는 값 {@code ""}.
     */
    public static Map<String, String> readParameters(String body) {
        Map<String, String> out = new LinkedHashMap<>();
        Document doc = parse(body);
        if (doc == null) {
            return out;
        }
        NodeList params = doc.getElementsByTagName("Parameter");
        for (int i = 0; i < params.getLength(); i++) {
            Element p = (Element) params.item(i);
            String id = p.getAttribute("id");
            if (id == null || id.isEmpty()) {
                continue;
            }
            out.put(id, p.getTextContent() == null ? "" : p.getTextContent());
        }
        return out;
    }

    /**
     * {@link #read} 와 같은 순서로 각 행의 {@code type} 속성을 돌려준다
     * (저장 트랜잭션의 insert/update/delete 판정용).
     *
     * <p>값은 {@code "insert"} / {@code "update"} / {@code "delete"} / {@code "normal"}.
     * 원본 파서와 동일하게 <b>첫 글자만</b>, <b>대소문자 무관</b>으로 판정한다
     * ({@code I/i}=insert, {@code U/u}=update, {@code D/d}=delete, 그 외/없음=normal).
     */
    public static Map<String, List<String>> readRowTypes(String body) {
        Map<String, List<String>> out = new LinkedHashMap<>();
        Document doc = parse(body);
        if (doc == null) {
            return out;
        }
        NodeList datasets = doc.getElementsByTagName("Dataset");
        for (int i = 0; i < datasets.getLength(); i++) {
            Element ds = (Element) datasets.item(i);
            String id = ds.getAttribute("id");
            if (id == null || id.isEmpty()) {
                continue;
            }
            List<String> types = out.computeIfAbsent(id, k -> new ArrayList<>());
            for (Element rows : childElements(ds, "Rows")) {
                for (Element r : childElements(rows, "Row")) {
                    types.add(rowType(r.getAttribute("type")));
                }
            }
        }
        return out;
    }

    /**
     * {@code ComService.doAction} 이 args 값의 공백을 리터럴 {@code %20} 으로 바꿔 보내는 것을 되돌린다.
     *
     * <p>{@code +} 는 <b>공백으로 바꾸지 않는다</b> — 클라이언트는 공백만 {@code %20} 으로 치환하고
     * 그 외에는 어떤 인코딩도 하지 않으므로, {@code +} 는 값에 들어 있던 진짜 {@code +} 다.
     * 잘못된 {@code %} 시퀀스는 원문 그대로 남긴다.
     */
    public static String decodePercent(String v) {
        if (v == null || v.indexOf('%') < 0) {
            return v;
        }
        int n = v.length();
        StringBuilder sb = new StringBuilder(n);
        java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
        int i = 0;
        while (i < n) {
            char ch = v.charAt(i);
            if (ch == '%' && i + 2 < n && isHex(v.charAt(i + 1)) && isHex(v.charAt(i + 2))) {
                buf.write((hex(v.charAt(i + 1)) << 4) | hex(v.charAt(i + 2)));
                i += 3;
            } else {
                if (buf.size() > 0) {
                    sb.append(new String(buf.toByteArray(), java.nio.charset.StandardCharsets.UTF_8));
                    buf.reset();
                }
                sb.append(ch);
                i++;
            }
        }
        if (buf.size() > 0) {
            sb.append(new String(buf.toByteArray(), java.nio.charset.StandardCharsets.UTF_8));
        }
        return sb.toString();
    }

    /**
     * 화면 코드가 {@code args:["menuSeq='"+v+"'"]} 처럼 값을 작은따옴표로 감싸 보내는 관례를 되돌린다
     * (클라이언트 {@code nexacro.stripQuote} 와 동일). 앞뒤 짝이 맞을 때만 벗긴다.
     */
    public static String stripQuote(String v) {
        if (v == null || v.length() < 2) {
            return v;
        }
        char f = v.charAt(0);
        char l = v.charAt(v.length() - 1);
        if ((f == '\'' && l == '\'') || (f == '"' && l == '"')) {
            return v.substring(1, v.length() - 1);
        }
        return v;
    }

    // --- 내부 ------------------------------------------------------------------

    private static Map<String, String> readRow(Element row) {
        Map<String, String> values = new LinkedHashMap<>();
        // <OrgRow> 안의 <Col> 은 직계 자식이 아니므로 자연히 제외된다 (원본 파서와 동일).
        for (Element col : childElements(row, "Col")) {
            String id = col.getAttribute("id");
            if (id == null || id.isEmpty()) {
                continue;
            }
            String text = col.getTextContent();
            // DOM 파서가 &amp; &lt; &gt; &quot; &apos; &#32; 등을 이미 복원해 준다.
            // 값은 trim 하지 않는다 — 원본 파서도 Col 내용을 trim 하지 않는다.
            values.put(id, text == null ? "" : text);
        }
        return values;
    }

    private static String rowType(String attr) {
        if (attr == null || attr.isEmpty()) {
            return "normal";
        }
        char c = Character.toUpperCase(attr.charAt(0));
        switch (c) {
            case 'I': return "insert";
            case 'U': return "update";
            case 'D': return "delete";
            default:  return "normal";
        }
    }

    private static List<Element> childElements(Element parent, String tagName) {
        List<Element> out = new ArrayList<>();
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node n = children.item(i);
            if (n.getNodeType() == Node.ELEMENT_NODE && tagName.equals(n.getNodeName())) {
                out.add((Element) n);
            }
        }
        return out;
    }

    /** 본문이 비어 있으면 null. 깨졌으면 IllegalArgumentException. */
    private static Document parse(String body) {
        if (body == null) {
            return null;
        }
        String trimmed = body.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        try {
            DocumentBuilder db = newSecureBuilder();
            InputSource is = new InputSource(new StringReader(trimmed));
            return db.parse(is);
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            // 원본 클라이언트가 프로토콜 오류에 쓰는 문구를 그대로 쓴다.
            throw new IllegalArgumentException("invalid nexacro communication format", e);
        }
    }

    /**
     * XXE 차단 DocumentBuilder.
     * DocumentBuilderFactory 는 thread-safe 가 아니므로 매 호출마다 새로 만든다.
     */
    private static DocumentBuilder newSecureBuilder() throws ParserConfigurationException {
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        // DOCTYPE 선언 자체를 거부 — XXE·billion-laughs 를 뿌리에서 막는다.
        setFeatureQuietly(f, "http://apache.org/xml/features/disallow-doctype-decl", true);
        setFeatureQuietly(f, "http://xml.org/sax/features/external-general-entities", false);
        setFeatureQuietly(f, "http://xml.org/sax/features/external-parameter-entities", false);
        setFeatureQuietly(f,
                "http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        f.setXIncludeAware(false);
        f.setExpandEntityReferences(false);
        f.setValidating(false);
        // 네임스페이스 비인식 — getElementsByTagName("Dataset") 이 리터럴 태그명으로 동작한다.
        f.setNamespaceAware(false);
        try {
            f.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            f.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        } catch (IllegalArgumentException ignored) {
            // 일부 구현체는 이 속성을 모른다. 위 feature 들로 이미 차단된다.
        }

        DocumentBuilder db = f.newDocumentBuilder();
        db.setEntityResolver((publicId, systemId) -> new InputSource(new StringReader("")));
        return db;
    }

    private static void setFeatureQuietly(DocumentBuilderFactory f, String feature, boolean value) {
        try {
            f.setFeature(feature, value);
        } catch (ParserConfigurationException ignored) {
            // 해당 feature 를 모르는 파서 구현. 나머지 방어가 남아 있다.
        }
    }

    private static boolean isHex(char c) {
        return (c >= '0' && c <= '9')
                || (c >= 'a' && c <= 'f')
                || (c >= 'A' && c <= 'F');
    }

    private static int hex(char c) {
        return Character.digit(c, 16);
    }
}
