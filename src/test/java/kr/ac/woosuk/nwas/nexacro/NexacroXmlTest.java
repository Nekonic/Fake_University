package kr.ac.woosuk.nwas.nexacro;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Nexacro Dataset XML 직렬화·파싱 검증.
 *
 * <p>이 테스트의 핵심은 {@link RuntimeScanner} — 원본 런타임의 응답 파서
 * ({@code nexacro._getXMLTagData/2/3/4}, {@code _getXMLAttributeID}, {@code _decodeXml},
 * {@code _pTransactionItem.__deserializeXMLFromStr}, {@code _pDataset._loadRecordFromXMLStr})
 * 를 CompBase.js / Framework.js 원문에서 1:1 로 옮긴 것이다.
 * {@link NexacroXmlWriter} 의 출력이 <b>실제 클라이언트 알고리즘</b>으로 읽히는지 확인한다.
 * 원본은 DOM 파서가 아니라 {@code indexOf} 스캐너를 쓰므로 (TransactionItem 이
 * {@code _check_responseXML=false} 로 고정), 태그 뒤 공백·자기닫기·리터럴 형태가
 * 문법이 아니라 프로토콜이다.
 */
class NexacroXmlTest {

    // ==========================================================================
    // 직렬화 — 프로토콜 형태
    // ==========================================================================

    @Nested
    @DisplayName("직렬화 형태 (스캐너가 강제하는 규칙)")
    class WriterShape {

        @Test
        @DisplayName("XML 선언이 오프셋 0 에 있다 — substr(0,10) 검사 통과")
        void xmlDeclarationAtOffsetZero() {
            String xml = NexacroXmlWriter.write(NexacroResponse.ok());

            assertTrue(xml.startsWith("<?xml version=\"1.0\" encoding=\"UTF-8\"?>"),
                    "XML 선언이 맨 앞에 없으면 클라이언트가 즉시 -1 을 낸다");
            // 원본: data.substr(0,10).toLowerCase().indexOf("<?xml") < 0  ->  -1
            assertTrue(xml.substring(0, 10).toLowerCase().contains("<?xml"));
            assertFalse(xml.startsWith("﻿"), "BOM 을 붙이면 안 된다");
        }

        @Test
        @DisplayName("루트 네임스페이스가 원본과 같다")
        void rootNamespace() {
            String xml = NexacroXmlWriter.write(NexacroResponse.ok());
            assertTrue(xml.contains(
                    "<Root xmlns=\"http://www.nexacroplatform.com/platform/dataset\">"));
        }

        @Test
        @DisplayName("<Parameters> 는 리터럴이고 첫 <Dataset 보다 앞에 온다")
        void parametersBlockIsLiteralAndPrecedesDatasets() {
            NexacroResponse res = NexacroResponse.ok().add(sampleDataset());
            String xml = NexacroXmlWriter.write(res);

            int params = xml.indexOf("<Parameters>");
            int close = xml.indexOf("</Parameters>");
            int firstDs = xml.indexOf("<Dataset ");

            assertTrue(params > -1, "속성 붙은 <Parameters ...> 나 <Parameters /> 는 매칭되지 않는다");
            assertTrue(close > params);
            assertTrue(firstDs > -1);
            assertTrue(close < firstDs,
                    "파서는 head = xml.substring(0, indexOf(\"<Dataset \")) 에서만 파라미터를 찾는다");
        }

        @Test
        @DisplayName("<Parameter / <Dataset / <Col 은 태그명 뒤 공백이 필수")
        void tagNamesHaveTrailingSpace() {
            NexacroResponse res = NexacroResponse.ok().add(sampleDataset());
            String xml = NexacroXmlWriter.write(res);

            assertTrue(xml.contains("<Parameter id=\"ErrorCode\" type=\"int\">"));
            assertTrue(xml.contains("<Dataset id=\"ds_list\">"));
            assertTrue(xml.contains("<Col id=\""));
            // 속성 없는 형태가 새어 나가면 파서가 못 읽는다.
            assertFalse(xml.contains("<Parameter>"));
            assertFalse(xml.contains("<Col>"));
        }

        @Test
        @DisplayName("<Column> 은 자기닫기 — _getXMLTagData4 는 \"/>\" 로만 끝을 찾는다")
        void columnTagsAreSelfClosing() {
            String xml = NexacroXmlWriter.write(NexacroResponse.ok().add(sampleDataset()));

            assertFalse(xml.contains("</Column>"),
                    "<Column></Column> 로 쓰면 컬럼이 0개로 파싱되어 모든 Col 값이 버려진다");
            assertTrue(xml.contains("<Column id=\"studNo\" type=\"STRING\" size=\"20\" />"));
        }

        @Test
        @DisplayName("<Rows> 는 리터럴이고, 행이 없어도 <Rows></Rows> 를 쓴다")
        void rowsLiteralAlwaysPresent() {
            NexacroDataset empty = new NexacroDataset("ds_empty",
                    Arrays.asList(new NexacroColumn("a", "STRING", 0)));
            String xml = NexacroXmlWriter.write(NexacroResponse.ok().add(empty));

            assertTrue(xml.contains("<Rows>"), "body.indexOf(\"<Rows>\") 가 리터럴로 찾는다");
            assertTrue(xml.contains("</Rows>"));
            assertFalse(xml.contains("<Rows />"));
        }

        @Test
        @DisplayName("<Col> 내부는 pretty-print 하지 않는다 — 내용이 trim 되지 않기 때문")
        void colContentIsInline() {
            String xml = NexacroXmlWriter.write(NexacroResponse.ok().add(sampleDataset()));

            Matcher m = Pattern.compile("<Col id=\"[^\"]+\">([^<]*)</Col>").matcher(xml);
            int found = 0;
            while (m.find()) {
                found++;
                String body = m.group(1);
                assertFalse(body.contains("\n"), "Col 내부 줄바꿈은 값에 그대로 섞인다: [" + body + "]");
                assertFalse(body.contains("\t"), "Col 내부 탭도 값이 된다: [" + body + "]");
            }
            assertTrue(found > 0);
        }

        @Test
        @DisplayName("ErrorCode 는 항상 명시적으로 출력된다 (빠지면 실패가 성공으로 둔갑)")
        void errorCodeAlwaysWritten() {
            String xml = NexacroXmlWriter.write(NexacroResponse.error(-9999, "만료"));
            assertTrue(xml.contains("<Parameter id=\"ErrorCode\" type=\"int\">-9999</Parameter>"));
        }
    }

    // ==========================================================================
    // NULL 생략 규약
    // ==========================================================================

    @Nested
    @DisplayName("NULL 컬럼 생략 규약")
    class NullOmission {

        @Test
        @DisplayName("null / 키 없음 -> <Col> 생략, 빈 문자열 -> <Col ... />")
        void nullOmittedEmptySelfClosed() {
            List<NexacroColumn> cols = Arrays.asList(
                    new NexacroColumn("hasValue", "STRING", 20),
                    new NexacroColumn("isEmpty", "STRING", 20),
                    new NexacroColumn("isNull", "STRING", 20),
                    new NexacroColumn("absent", "STRING", 20));

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("hasValue", "X");
            row.put("isEmpty", "");
            row.put("isNull", null);
            // "absent" 는 키 자체를 넣지 않는다.

            String xml = NexacroXmlWriter.write(
                    NexacroResponse.ok().add(new NexacroDataset("ds", cols).addRow(row)));

            assertTrue(xml.contains("<Col id=\"hasValue\">X</Col>"));
            assertTrue(xml.contains("<Col id=\"isEmpty\" />"));
            assertFalse(xml.contains("<Col id=\"isNull\""), "null 은 Col 요소 자체가 없어야 한다");
            assertFalse(xml.contains("<Col id=\"absent\""), "키가 없으면 Col 요소 자체가 없어야 한다");

            // ColumnInfo 에는 4개 컬럼이 모두 선언되어 있어야 한다 —
            // 선언이 빠지면 클라이언트가 해당 <Col> 을 통째로 버린다.
            assertTrue(xml.contains("<Column id=\"isNull\" type=\"STRING\" size=\"20\" />"));
            assertTrue(xml.contains("<Column id=\"absent\" type=\"STRING\" size=\"20\" />"));
        }

        @Test
        @DisplayName("클라이언트에서 생략=undefined, 자기닫기=\"\" 로 구분된다")
        void scannerSeesNullVsEmpty() {
            List<NexacroColumn> cols = Arrays.asList(
                    new NexacroColumn("a", "STRING", 20),
                    new NexacroColumn("b", "STRING", 20));
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("a", "");
            row.put("b", null);

            String xml = NexacroXmlWriter.write(
                    NexacroResponse.ok().add(new NexacroDataset("ds", cols).addRow(row)));

            RuntimeScanner.Result r = RuntimeScanner.deserialize(xml);
            Map<String, String> parsed = r.datasets.get("ds").get(0);

            assertTrue(parsed.containsKey("a"));
            assertEquals("", parsed.get("a"));
            assertFalse(parsed.containsKey("b"), "생략된 Col 은 클라이언트에서 undefined 다");
        }

        @Test
        @DisplayName("gds_menu 회귀 — 리프 행은 folderYn 컬럼이 통째로 빠져야 메뉴 클릭이 산다")
        void menuLeafRowsOmitFolderYn() {
            // LeftFrame oncellclick:
            //   if (folderYn != null) { 토글하고 return; }   <- "" 로 내보내면 리프 클릭이 전부 흡수된다
            List<NexacroColumn> cols = Arrays.asList(
                    new NexacroColumn("menuSeq", "STRING", 10),
                    new NexacroColumn("menuNm", "STRING", 100),
                    new NexacroColumn("menuUrl", "STRING", 200),
                    new NexacroColumn("folderYn", "STRING", 1));

            Map<String, Object> folder = new LinkedHashMap<>();
            folder.put("menuSeq", "5713");
            folder.put("menuNm", "학생서비스");
            folder.put("menuUrl", "");
            folder.put("folderYn", "0");

            Map<String, Object> leaf = new LinkedHashMap<>();
            leaf.put("menuSeq", "6163");
            leaf.put("menuNm", "수강신청");
            leaf.put("menuUrl", "hak/ccr::extCcrCTlsnReqForStud.xfdl");
            // folderYn 키 없음 -> null

            String xml = NexacroXmlWriter.write(NexacroResponse.ok()
                    .add(new NexacroDataset("ds_menu", cols).addRow(folder).addRow(leaf)));

            RuntimeScanner.Result r = RuntimeScanner.deserialize(xml);
            List<Map<String, String>> rows = r.datasets.get("ds_menu");

            assertEquals("0", rows.get(0).get("folderYn"));
            assertFalse(rows.get(1).containsKey("folderYn"),
                    "리프 행에 folderYn 이 있으면 좌측 메뉴 클릭이 절대 화면을 열지 못한다");
        }

        @Test
        @DisplayName("gds_menu 는 useclientlayout=true — 응답 ColumnInfo 가 무시돼도 값이 실린다")
        void gdsMenuClientLayoutPath() {
            // AppMainFrame.xadl.js 에서 gds_menu / gds_myMenu 만 useclientlayout="true" 다.
            // 이 경우 클라이언트는 _setColInfoFromXMLStr 을 건너뛰고 곧장 indexOf("<Rows>") 로 간다.
            // 즉 우리 ColumnInfo 는 읽히지 않고, <Col id> 가 xadl 선언 컬럼명과 맞아야만 값이 들어간다.
            List<NexacroColumn> cols = Arrays.asList(
                    new NexacroColumn("menuSeq", "STRING", 10),
                    new NexacroColumn("menuNm", "STRING", 100),
                    new NexacroColumn("folderYn", "STRING", 1),
                    new NexacroColumn("notInXadl", "STRING", 10));

            Map<String, Object> folder = new LinkedHashMap<>();
            folder.put("menuSeq", "5713");
            folder.put("menuNm", "학생서비스");
            folder.put("folderYn", "0");
            folder.put("notInXadl", "버려질 값");

            Map<String, Object> leaf = new LinkedHashMap<>();
            leaf.put("menuSeq", "6163");
            leaf.put("menuNm", "수강신청");

            String xml = NexacroXmlWriter.write(NexacroResponse.ok()
                    .add(new NexacroDataset("ds_menu", cols).addRow(folder).addRow(leaf)));

            RuntimeScanner.clientLayout.put("ds_menu",
                    Arrays.asList("menuSeq", "menuNm", "folderYn"));
            try {
                List<Map<String, String>> rows =
                        RuntimeScanner.deserialize(xml).datasets.get("ds_menu");

                assertEquals("5713", rows.get(0).get("menuSeq"));
                assertEquals("0", rows.get(0).get("folderYn"));
                assertFalse(rows.get(0).containsKey("notInXadl"),
                        "xadl 에 없는 컬럼은 조용히 버려진다");
                assertFalse(rows.get(1).containsKey("folderYn"),
                        "useclientlayout 경로에서도 생략된 Col 은 undefined 다");
            } finally {
                RuntimeScanner.clientLayout.clear();
            }
        }
    }

    // ==========================================================================
    // 이스케이프
    // ==========================================================================

    @Nested
    @DisplayName("이스케이프")
    class Escaping {

        @Test
        @DisplayName("SERVER 모드는 원본 서버 그대로 — 공백 &#32;, 작은따옴표 &apos;")
        void serverModeEncodesSpaceAndApostrophe() {
            String enc = NexacroXmlWriter.escape("a b'c&d<e>f\"g",
                    NexacroXmlWriter.EscapeMode.SERVER);
            assertEquals("a&#32;b&apos;c&amp;d&lt;e&gt;f&quot;g", enc);
        }

        @Test
        @DisplayName("SERVER 모드는 CR/LF/TAB 도 수치 참조로 인코딩한다")
        void serverModeEncodesWhitespaceControls() {
            assertEquals("a&#13;&#10;b&#9;c",
                    NexacroXmlWriter.escape("a\r\nb\tc", NexacroXmlWriter.EscapeMode.SERVER));
        }

        @Test
        @DisplayName("MINIMAL 모드는 & < > \" ' 만 처리하고 공백은 그대로 둔다")
        void minimalModeKeepsSpaces() {
            String enc = NexacroXmlWriter.escape("a b'c&d<e>f\"g",
                    NexacroXmlWriter.EscapeMode.MINIMAL);
            assertEquals("a b&apos;c&amp;d&lt;e&gt;f&quot;g", enc);
        }

        @Test
        @DisplayName("두 모드 모두 클라이언트 _decodeXml 로 원문이 복원된다")
        void bothModesRoundTripThroughClientDecoder() {
            String original = "홍 길동 & 'quote' <tag> \"dq\"";
            assertEquals(original, RuntimeScanner.decodeXml(
                    NexacroXmlWriter.escape(original, NexacroXmlWriter.EscapeMode.SERVER)));
            assertEquals(original, RuntimeScanner.decodeXml(
                    NexacroXmlWriter.escape(original, NexacroXmlWriter.EscapeMode.MINIMAL)));
        }

        @Test
        @DisplayName("숫자/날짜 컬럼 값은 공백 인코딩 대상이 아니다 (원본 _saveXML 과 동일)")
        void numericColumnsAreNotSpaceEncoded() {
            List<NexacroColumn> cols = Arrays.asList(
                    new NexacroColumn("pnt", "BIGDECIMAL", 0),
                    new NexacroColumn("cnt", "INT", 0),
                    new NexacroColumn("nm", "STRING", 100));
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("pnt", new BigDecimal("3.0"));
            row.put("cnt", 12);
            row.put("nm", "자료 구조");

            String xml = NexacroXmlWriter.write(
                    NexacroResponse.ok().add(new NexacroDataset("ds", cols).addRow(row)),
                    NexacroXmlWriter.EscapeMode.SERVER);

            assertTrue(xml.contains("<Col id=\"pnt\">3.0</Col>"));
            assertTrue(xml.contains("<Col id=\"cnt\">12</Col>"));
            // STRING 만 공백 인코딩. toIntFromText/toDecimalFromText 는 _decodeXml 을 태우지 않는다.
            assertTrue(xml.contains("<Col id=\"nm\">자료&#32;구조</Col>"));
        }

        @Test
        @DisplayName("BigDecimal 은 지수 표기 없이 나간다")
        void bigDecimalUsesPlainString() {
            List<NexacroColumn> cols =
                    Arrays.asList(new NexacroColumn("amt", "BIGDECIMAL", 0));
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("amt", new BigDecimal("1E+7"));

            String xml = NexacroXmlWriter.write(
                    NexacroResponse.ok().add(new NexacroDataset("ds", cols).addRow(row)));
            assertTrue(xml.contains("<Col id=\"amt\">10000000</Col>"), xml);
        }

        @Test
        @DisplayName("적대적인 값이 스캐너 구조를 깨뜨리지 못한다")
        void hostileValuesCannotBreakTheScanner() {
            // 값 안에 </Col>, </Dataset>, <Row 가 들어가면 문자열 스캐너가 통째로 어긋난다.
            String hostile = "</Col></Rows></Dataset><Dataset id=\"evil\"><Row><Col id=\"x\">1";

            List<NexacroColumn> cols = Arrays.asList(
                    new NexacroColumn("payload", "STRING", 500),
                    new NexacroColumn("after", "STRING", 20));
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("payload", hostile);
            row.put("after", "OK");

            String xml = NexacroXmlWriter.write(
                    NexacroResponse.ok().add(new NexacroDataset("ds", cols).addRow(row)));

            RuntimeScanner.Result r = RuntimeScanner.deserialize(xml);
            assertEquals(1, r.datasets.size(), "가짜 Dataset 이 주입되면 안 된다");
            assertNull(r.datasets.get("evil"));

            Map<String, String> parsed = r.datasets.get("ds").get(0);
            assertEquals(hostile, parsed.get("payload"), "값은 정확히 복원되어야 한다");
            assertEquals("OK", parsed.get("after"), "뒤 컬럼이 살아 있어야 한다");
        }

        @Test
        @DisplayName("id 속성의 큰따옴표도 이스케이프된다 (_getXMLAttributeID 가 첫 \" 에서 자른다)")
        void attributeQuotesAreEscaped() {
            NexacroDataset ds = new NexacroDataset("ds\"evil",
                    Arrays.asList(new NexacroColumn("a", "STRING", 10)));
            String xml = NexacroXmlWriter.write(NexacroResponse.ok().add(ds));
            assertTrue(xml.contains("<Dataset id=\"ds&quot;evil\">"), xml);
        }
    }

    // ==========================================================================
    // 왕복
    // ==========================================================================

    @Nested
    @DisplayName("왕복 검증")
    class RoundTrip {

        @Test
        @DisplayName("Writer 출력 -> 원본 런타임 스캐너 파싱")
        void writerOutputParsesWithRuntimeScanner() {
            NexacroResponse res = NexacroResponse.ok()
                    .param("totalCount", "int", "2")
                    .add(sampleDataset());

            RuntimeScanner.Result r = RuntimeScanner.deserialize(NexacroXmlWriter.write(res));

            assertEquals(0, r.errorCode);
            assertEquals("SUCCESS", r.errorMsg);
            assertEquals("2", r.params.get("totalCount"));

            List<Map<String, String>> rows = r.datasets.get("ds_list");
            assertEquals(2, rows.size());
            assertEquals("20240001", rows.get(0).get("studNo"));
            assertEquals("홍길동", rows.get(0).get("studNm"));
            assertEquals("3", rows.get(0).get("grade"));
            assertEquals("20240002", rows.get(1).get("studNo"));
            assertEquals("김철수", rows.get(1).get("studNm"));
            assertFalse(rows.get(1).containsKey("grade"), "null 은 생략되어 undefined 여야 한다");
        }

        @Test
        @DisplayName("Writer 출력 -> NexacroXmlReader 파싱")
        void writerOutputParsesWithOurReader() {
            NexacroResponse res = NexacroResponse.ok()
                    .param("isMobile", "N")
                    .add(sampleDataset());
            String xml = NexacroXmlWriter.write(res);

            Map<String, List<Map<String, String>>> in = NexacroXmlReader.read(xml);
            List<Map<String, String>> rows = in.get("ds_list");

            assertEquals(2, rows.size());
            assertEquals("홍길동", rows.get(0).get("studNm"));
            assertFalse(rows.get(1).containsKey("grade"));

            Map<String, String> params = NexacroXmlReader.readParameters(xml);
            assertEquals("0", params.get("ErrorCode"));
            assertEquals("SUCCESS", params.get("ErrorMsg"));
            assertEquals("N", params.get("isMobile"));
        }

        @Test
        @DisplayName("공백·한글·특수문자가 SERVER 모드 왕복에서 바이트 단위로 보존된다")
        void awkwardValuesSurviveRoundTrip() {
            String[] values = {
                    "  앞뒤 공백  ",
                    "탭\t포함",
                    "줄\n바꿈",
                    "a & b < c > d \" e ' f",
                    "%20 은 리터럴로 남는다",
                    "",
            };

            List<NexacroColumn> cols = new ArrayList<>();
            Map<String, Object> row = new LinkedHashMap<>();
            for (int i = 0; i < values.length; i++) {
                cols.add(new NexacroColumn("c" + i, "STRING", 500));
                row.put("c" + i, values[i]);
            }

            String xml = NexacroXmlWriter.write(
                    NexacroResponse.ok().add(new NexacroDataset("ds", cols).addRow(row)));

            Map<String, String> viaScanner = RuntimeScanner.deserialize(xml)
                    .datasets.get("ds").get(0);
            Map<String, String> viaReader = NexacroXmlReader.read(xml).get("ds").get(0);

            for (int i = 0; i < values.length; i++) {
                assertEquals(values[i], viaScanner.get("c" + i), "scanner c" + i);
                assertEquals(values[i], viaReader.get("c" + i), "reader c" + i);
            }
        }

        @Test
        @DisplayName("행 수천 개도 형태가 유지된다 (selectMain 대량 응답)")
        void largeDatasetKeepsShape() {
            List<NexacroColumn> cols = Arrays.asList(
                    new NexacroColumn("code", "STRING", 20),
                    new NexacroColumn("nm", "STRING", 100));
            NexacroDataset ds = new NexacroDataset("ds_cmmnCode", cols);
            for (int i = 0; i < 3000; i++) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("code", "CC" + i);
                row.put("nm", "코드 " + i);
                ds.addRow(row);
            }

            RuntimeScanner.Result r = RuntimeScanner.deserialize(
                    NexacroXmlWriter.write(NexacroResponse.ok().add(ds)));

            List<Map<String, String>> rows = r.datasets.get("ds_cmmnCode");
            assertEquals(3000, rows.size());
            assertEquals("코드 2999", rows.get(2999).get("nm"));
        }
    }

    // ==========================================================================
    // 오류 응답
    // ==========================================================================

    @Nested
    @DisplayName("오류 응답 (ANALYSIS.md 5절)")
    class ErrorResponses {

        @Test
        @DisplayName("실제 오류응답 XML 을 파싱하면 ErrorCode=-1 이 나온다 (런타임 스캐너)")
        void analysisErrorXmlYieldsMinusOneViaScanner() {
            RuntimeScanner.Result r = RuntimeScanner.deserialize(ANALYSIS_ERROR_XML);

            assertEquals(-1, r.errorCode);
            assertEquals("Required DataSet parameter 'ds_cond' is not present", r.errorMsg,
                    "&#32; 와 &apos; 가 _decodeXml 로 복원되어야 한다");
        }

        @Test
        @DisplayName("실제 오류응답 XML 을 NexacroXmlReader 로 읽어도 ErrorCode=-1")
        void analysisErrorXmlYieldsMinusOneViaReader() {
            Map<String, String> params = NexacroXmlReader.readParameters(ANALYSIS_ERROR_XML);

            assertEquals("-1", params.get("ErrorCode"));
            assertEquals(-1, Integer.parseInt(params.get("ErrorCode")));
            assertEquals("Required DataSet parameter 'ds_cond' is not present",
                    params.get("ErrorMsg"));
            assertTrue(NexacroXmlReader.read(ANALYSIS_ERROR_XML).isEmpty());
        }

        @Test
        @DisplayName("우리 Writer 가 만든 -1 응답이 원본 응답과 동일한 바이트다")
        void ourMissingDatasetResponseMatchesTheOriginal() {
            String xml = NexacroXmlWriter.write(NexacroResponse.missingDataset("ds_cond"),
                    NexacroXmlWriter.EscapeMode.SERVER);

            assertTrue(xml.contains("<Parameter id=\"ErrorCode\" type=\"int\">-1</Parameter>"));
            assertTrue(xml.contains("Required&#32;DataSet&#32;parameter&#32;&apos;ds_cond&apos;"
                    + "&#32;is&#32;not&#32;present"), xml);

            RuntimeScanner.Result r = RuntimeScanner.deserialize(xml);
            assertEquals(-1, r.errorCode);
            assertEquals("Required DataSet parameter 'ds_cond' is not present", r.errorMsg);
        }

        @Test
        @DisplayName("ErrorCode<0 이면 클라이언트가 데이터셋을 아예 로드하지 않는다")
        void datasetsAreNotLoadedOnError() {
            // datasetloadtype 기본값이 "onsuccess" 라 음수면 조기 반환한다.
            NexacroResponse res = NexacroResponse
                    .error(NexacroResponse.ERROR_GENERAL, "오류")
                    .add(sampleDataset());

            RuntimeScanner.Result r = RuntimeScanner.deserialize(NexacroXmlWriter.write(res));

            assertEquals(-9998, r.errorCode);
            assertTrue(r.datasets.isEmpty(), "실패 응답에 Dataset 을 실어도 클라이언트는 버린다");
        }

        @Test
        @DisplayName("-9999 는 세션 만료 전용 코드다")
        void sessionExpiredCode() {
            String xml = NexacroXmlWriter.write(NexacroResponse.sessionExpired(null));
            assertEquals(-9999, RuntimeScanner.deserialize(xml).errorCode);
        }

        @Test
        @DisplayName("XML 선언이 없으면 클라이언트가 -1 을 낸다 (회귀 방지용 반례)")
        void missingXmlDeclarationIsRejectedByClient() {
            String bad = "<Root xmlns=\"http://www.nexacroplatform.com/platform/dataset\">"
                    + "<Parameters><Parameter id=\"ErrorCode\" type=\"int\">0</Parameter>"
                    + "</Parameters></Root>";
            RuntimeScanner.Result r = RuntimeScanner.deserialize(bad);
            assertEquals(-1, r.errorCode);
            assertEquals("invalid nexacro communication format", r.errorMsg);
        }

        @Test
        @DisplayName("ErrorCode 가 비수치면 클라이언트는 조용히 0(성공)으로 읽는다")
        void nonNumericErrorCodeFallsThroughAsSuccess() {
            // parseInt("")|0 == 0. 이 함정 때문에 Writer 는 ErrorCode 를 항상 명시한다.
            String bad = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                    + "<Root><Parameters>"
                    + "<Parameter id=\"ErrorCode\" type=\"int\"></Parameter>"
                    + "</Parameters></Root>";
            assertEquals(0, RuntimeScanner.deserialize(bad).errorCode);
        }
    }

    // ==========================================================================
    // 요청 파싱
    // ==========================================================================

    @Nested
    @DisplayName("요청 본문 파싱 (NexacroXmlReader)")
    class RequestParsing {

        @Test
        @DisplayName("입력 데이터셋과 파라미터를 뽑는다")
        void readsDatasetsAndParameters() {
            Map<String, List<Map<String, String>>> in = NexacroXmlReader.read(CLIENT_REQUEST);
            Map<String, String> cond = NexacroXmlReader.firstRow(in, "ds_cond_0");

            assertEquals("2026", cond.get("yyyy"));
            assertEquals("08", cond.get("mm"));
            assertEquals("", cond.get("dd"), "<Col ... /> 는 빈 문자열이다");

            Map<String, String> params = NexacroXmlReader.readParameters(CLIENT_REQUEST);
            assertEquals("N", params.get("isMobile"));
            assertEquals("Y", params.get("__CHK_SESSION__"));
            assertEquals("", params.get("__PRGM_ID__"),
                    "자기닫기 Parameter 는 빈 문자열로 온다");
        }

        @Test
        @DisplayName("firstRow 는 없는 데이터셋에 대해 빈 Map 을 준다 (null 아님)")
        void firstRowOnMissingDataset() {
            Map<String, List<Map<String, String>>> in = NexacroXmlReader.read(CLIENT_REQUEST);
            assertNotNull(NexacroXmlReader.firstRow(in, "ds_nope"));
            assertTrue(NexacroXmlReader.firstRow(in, "ds_nope").isEmpty());
            assertTrue(NexacroXmlReader.firstRow(null, "ds_cond_0").isEmpty());
        }

        @Test
        @DisplayName("args 의 %20 만 되돌린다 — + 는 건드리지 않는다")
        void percentDecodeOnlyHandlesRealEscapes() {
            Map<String, String> params = NexacroXmlReader.readParameters(CLIENT_REQUEST);
            assertEquals("홍%20길동", params.get("searchWord"), "XML 단계에서는 %20 그대로다");
            assertEquals("홍 길동", NexacroXmlReader.decodePercent(params.get("searchWord")));

            assertEquals("a+b", NexacroXmlReader.decodePercent("a+b"),
                    "클라이언트는 공백만 %20 으로 바꾼다. + 는 진짜 + 다");
            assertEquals("100%", NexacroXmlReader.decodePercent("100%"));
            assertEquals("50%z9", NexacroXmlReader.decodePercent("50%z9"));
            assertEquals("한글", NexacroXmlReader.decodePercent("%ED%95%9C%EA%B8%80"));
            assertNull(NexacroXmlReader.decodePercent(null));
        }

        @Test
        @DisplayName("화면이 감싸 보내는 작은따옴표를 벗긴다")
        void stripQuoteMatchesClientConvention() {
            assertEquals("6163", NexacroXmlReader.stripQuote("'6163'"));
            assertEquals("6163", NexacroXmlReader.stripQuote("\"6163\""));
            assertEquals("6163", NexacroXmlReader.stripQuote("6163"));
            assertEquals("'6163", NexacroXmlReader.stripQuote("'6163"), "짝이 안 맞으면 그대로");
        }

        @Test
        @DisplayName("저장 트랜잭션의 Row type 과 OrgRow 를 처리한다")
        void handlesRowTypesAndOrgRow() {
            String saveBody =
                    "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                            + "<Root>\n"
                            + "\t<Dataset id=\"ds_list\">\n"
                            + "\t\t<ColumnInfo>\n"
                            + "\t\t\t<Column id=\"seq\" type=\"STRING\" size=\"10\" />\n"
                            + "\t\t\t<Column id=\"nm\" type=\"STRING\" size=\"50\" />\n"
                            + "\t\t</ColumnInfo>\n"
                            + "\t\t<Rows>\n"
                            + "\t\t\t<Row type=\"delete\"><Col id=\"seq\">3</Col></Row>\n"
                            + "\t\t\t<Row type=\"insert\"><Col id=\"nm\">신규</Col></Row>\n"
                            + "\t\t\t<Row type=\"update\">\n"
                            + "\t\t\t\t<Col id=\"seq\">1</Col>\n"
                            + "\t\t\t\t<Col id=\"nm\">수정후</Col>\n"
                            + "\t\t\t\t<OrgRow><Col id=\"nm\">수정전</Col></OrgRow>\n"
                            + "\t\t\t</Row>\n"
                            + "\t\t\t<Row><Col id=\"seq\">9</Col></Row>\n"
                            + "\t\t</Rows>\n"
                            + "\t</Dataset>\n"
                            + "</Root>";

            List<Map<String, String>> rows = NexacroXmlReader.read(saveBody).get("ds_list");
            assertEquals(4, rows.size());
            assertEquals("3", rows.get(0).get("seq"));
            assertEquals("신규", rows.get(1).get("nm"));
            assertEquals("수정후", rows.get(2).get("nm"),
                    "OrgRow 안의 Col 은 현재 값을 덮어쓰면 안 된다");

            List<String> types = NexacroXmlReader.readRowTypes(saveBody).get("ds_list");
            assertEquals(Arrays.asList("delete", "insert", "update", "normal"), types);
        }

        @Test
        @DisplayName("빈 본문은 예외가 아니라 빈 결과다 (args 없는 GET 트랜잭션)")
        void emptyBodyIsNotAnError() {
            // Iject.transaction 경유의 main/logout.do 는 본문 없는 GET 으로 나간다.
            assertTrue(NexacroXmlReader.read(null).isEmpty());
            assertTrue(NexacroXmlReader.read("").isEmpty());
            assertTrue(NexacroXmlReader.read("   \n ").isEmpty());
            assertTrue(NexacroXmlReader.readParameters("").isEmpty());
        }

        @Test
        @DisplayName("깨진 XML 은 IllegalArgumentException")
        void malformedXmlThrows() {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> NexacroXmlReader.read("<Root><Dataset id=\"x\"></Root>"));
            assertEquals("invalid nexacro communication format", e.getMessage());
        }

        @Test
        @DisplayName("XXE — 외부 엔티티가 든 DOCTYPE 은 거부된다")
        void xxeIsBlocked() {
            String xxe =
                    "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                            + "<!DOCTYPE Root [ <!ENTITY xxe SYSTEM \"file:///etc/passwd\"> ]>\n"
                            + "<Root><Dataset id=\"ds\"><ColumnInfo>"
                            + "<Column id=\"a\" type=\"STRING\" size=\"10\" /></ColumnInfo>"
                            + "<Rows><Row><Col id=\"a\">&xxe;</Col></Row></Rows>"
                            + "</Dataset></Root>";

            assertThrows(IllegalArgumentException.class, () -> NexacroXmlReader.read(xxe));
            assertThrows(IllegalArgumentException.class,
                    () -> NexacroXmlReader.readParameters(xxe));
        }

        @Test
        @DisplayName("XXE — 파라미터 엔티티/외부 DTD 도 거부된다")
        void externalDtdIsBlocked() {
            String dtd = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                    + "<!DOCTYPE Root SYSTEM \"http://127.0.0.1:1/evil.dtd\">\n"
                    + "<Root></Root>";
            assertThrows(IllegalArgumentException.class, () -> NexacroXmlReader.read(dtd));
        }

        @Test
        @DisplayName("billion laughs 도 DOCTYPE 거부에서 막힌다")
        void entityExpansionIsBlocked() {
            String bomb = "<?xml version=\"1.0\"?>\n"
                    + "<!DOCTYPE lolz [\n"
                    + " <!ENTITY lol \"lol\">\n"
                    + " <!ENTITY lol2 \"&lol;&lol;&lol;&lol;&lol;\">\n"
                    + " <!ENTITY lol3 \"&lol2;&lol2;&lol2;&lol2;&lol2;\">\n"
                    + "]>\n"
                    + "<Root><Dataset id=\"d\"><Rows><Row>"
                    + "<Col id=\"a\">&lol3;</Col></Row></Rows></Dataset></Root>";
            assertThrows(IllegalArgumentException.class, () -> NexacroXmlReader.read(bomb));
        }
    }

    // ==========================================================================
    // 컬럼 타입 테이블
    // ==========================================================================

    @Nested
    @DisplayName("NexacroColumn 타입/크기 테이블")
    class ColumnTypes {

        @Test
        @DisplayName("타입 이름은 대소문자 무관, 알 수 없으면 STRING 으로 강등")
        void typeNameResolution() {
            assertEquals(NexacroColumn.NTYPE_STRING,
                    new NexacroColumn("a", "STRING", 0).getNtype());
            assertEquals(NexacroColumn.NTYPE_STRING,
                    new NexacroColumn("a", "string", 0).getNtype());
            assertEquals(NexacroColumn.NTYPE_INT, new NexacroColumn("a", "INT", 0).getNtype());
            assertEquals(NexacroColumn.NTYPE_DECIMAL,
                    new NexacroColumn("a", "BIGDECIMAL", 0).getNtype());
            assertEquals(NexacroColumn.NTYPE_DECIMAL,
                    new NexacroColumn("a", "decimal", 0).getNtype());
            assertEquals(NexacroColumn.NTYPE_DATE, new NexacroColumn("a", "DATE", 0).getNtype());
            assertEquals(NexacroColumn.NTYPE_FLOAT,
                    new NexacroColumn("a", "double", 0).getNtype());

            NexacroColumn unknown = new NexacroColumn("a", "WAT", 0);
            assertEquals(NexacroColumn.NTYPE_STRING, unknown.getNtype());
            assertEquals("STRING", unknown.getType());
        }

        @Test
        @DisplayName("size 가 0 이하면 nexacro.DataUtils._default_sizes 가 적용된다")
        void defaultSizes() {
            assertEquals(256, new NexacroColumn("a", "STRING", 0).getSize());
            assertEquals(4, new NexacroColumn("a", "INT", 0).getSize());
            assertEquals(16, new NexacroColumn("a", "BIGDECIMAL", 0).getSize());
            assertEquals(6, new NexacroColumn("a", "DATE", 0).getSize());
            assertEquals(9, new NexacroColumn("a", "TIME", 0).getSize());
            assertEquals(17, new NexacroColumn("a", "DATETIME", 0).getSize());
            assertEquals(32, new NexacroColumn("a", "STRING", 32).getSize());
        }

        @Test
        @DisplayName("빈 id 는 거부한다 — 파서가 id=\" 로 컬럼을 식별한다")
        void blankIdRejected() {
            assertThrows(IllegalArgumentException.class, () -> new NexacroColumn("", "STRING", 0));
            assertThrows(IllegalArgumentException.class,
                    () -> new NexacroColumn(null, "STRING", 0));
        }

        @Test
        @DisplayName("중복 컬럼 id 는 첫 번째만 유효하다 (원본 _addColumn 과 동일)")
        void duplicateColumnIdKeepsFirst() {
            NexacroDataset ds = new NexacroDataset("ds", Arrays.asList(
                    new NexacroColumn("a", "STRING", 10),
                    new NexacroColumn("a", "INT", 0)));
            assertEquals(NexacroColumn.NTYPE_STRING, ds.column("a").getNtype());
        }
    }

    // ==========================================================================
    // fixtures
    // ==========================================================================

    /**
     * ANALYSIS.md 5절: 입력 데이터셋 누락 시 원본 서버가 돌려준 응답.
     * 원본 서버는 공백을 {@code &#32;}, 작은따옴표를 {@code &apos;} 로 인코딩해 내보냈다.
     */
    private static final String ANALYSIS_ERROR_XML =
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                    + "<Root xmlns=\"http://www.nexacroplatform.com/platform/dataset\">\n"
                    + "\t<Parameters>\n"
                    + "\t\t<Parameter id=\"ErrorCode\" type=\"int\">-1</Parameter>\n"
                    + "\t\t<Parameter id=\"ErrorMsg\" type=\"string\">"
                    + "Required&#32;DataSet&#32;parameter&#32;&apos;ds_cond&apos;"
                    + "&#32;is&#32;not&#32;present</Parameter>\n"
                    + "\t</Parameters>\n"
                    + "</Root>";

    /** 클라이언트 {@code __serializeXML} 이 실제로 만드는 형태. */
    private static final String CLIENT_REQUEST =
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                    + "<Root xmlns=\"http://www.nexacroplatform.com/platform/dataset\">\n"
                    + "\t<Parameters>\n"
                    + "\t\t<Parameter id=\"isMobile\">N</Parameter>\n"
                    + "\t\t<Parameter id=\"searchWord\">홍%20길동</Parameter>\n"
                    + "\t\t<Parameter id=\"__PRGM_ID__\" />\n"
                    + "\t\t<Parameter id=\"__CHK_SESSION__\">Y</Parameter>\n"
                    + "\t</Parameters>\n"
                    + "\t<Dataset id=\"ds_cond_0\">\n"
                    + "\t\t<ColumnInfo>\n"
                    + "\t\t\t<Column id=\"yyyy\" type=\"STRING\" size=\"4\" />\n"
                    + "\t\t\t<Column id=\"mm\" type=\"STRING\" size=\"2\" />\n"
                    + "\t\t\t<Column id=\"dd\" type=\"STRING\" size=\"2\" />\n"
                    + "\t\t</ColumnInfo>\n"
                    + "\t\t<Rows>\n"
                    + "\t\t\t<Row>\n"
                    + "\t\t\t\t<Col id=\"yyyy\">2026</Col>\n"
                    + "\t\t\t\t<Col id=\"mm\">08</Col>\n"
                    + "\t\t\t\t<Col id=\"dd\" />\n"
                    + "\t\t\t</Row>\n"
                    + "\t\t</Rows>\n"
                    + "\t</Dataset>\n"
                    + "</Root>";

    private static NexacroDataset sampleDataset() {
        List<NexacroColumn> cols = Arrays.asList(
                new NexacroColumn("studNo", "STRING", 20),
                new NexacroColumn("studNm", "STRING", 50),
                new NexacroColumn("grade", "INT", 0));

        Map<String, Object> r1 = new LinkedHashMap<>();
        r1.put("studNo", "20240001");
        r1.put("studNm", "홍길동");
        r1.put("grade", 3);

        Map<String, Object> r2 = new LinkedHashMap<>();
        r2.put("studNo", "20240002");
        r2.put("studNm", "김철수");
        r2.put("grade", null); // 생략되어야 한다

        return new NexacroDataset("ds_list", cols).addRow(r1).addRow(r2);
    }

    // ==========================================================================
    // 원본 런타임 응답 파서 이식본
    // ==========================================================================

    /**
     * CompBase.js / Framework.js 의 응답 파싱 경로를 그대로 옮긴 것.
     * 우리 Writer 출력이 <b>실제 클라이언트 알고리즘</b>으로 읽히는지 검증하는 데만 쓴다.
     *
     * <p>이식 대상: {@code nexacro._getXMLTagData/2/3/4}, {@code _getXMLAttributeID},
     * {@code _getXMLAttributeData}, {@code nexacro._decodeXml},
     * {@code _pTransactionItem.__deserializeXML(FromStr)},
     * {@code _pDataset._loadFromXMLStr / _setColInfoFromXMLStr / _loadRecordFromXMLStr}.
     */
    static final class RuntimeScanner {

        static final class Result {
            int errorCode;
            String errorMsg;
            final Map<String, String> params = new LinkedHashMap<>();
            /** datasetId -> rows. 행 Map 에 키가 없으면 클라이언트의 undefined 다. */
            final Map<String, List<Map<String, String>>> datasets = new LinkedHashMap<>();
        }

        /** [content, attrs, start, next] */
        private static final class Tag {
            final String content;
            final String attrs;
            final int start;
            final int next;

            Tag(String content, String attrs, int start, int next) {
                this.content = content;
                this.attrs = attrs;
                this.start = start;
                this.next = next;
            }
        }

        // --- nexacro._getXMLTagData ---
        private static Tag tagData(String a, int b, String open, String close) {
            int e = a.indexOf(open, Math.max(b, 0));
            if (e <= -1) {
                return null;
            }
            int f = e + open.length();
            int g = a.indexOf(close, f);
            if (g > -1) {
                return new Tag(a.substring(f, g), "", e, g + close.length());
            }
            return new Tag(a.substring(f), "", e, a.length());
        }

        // --- nexacro._getXMLTagData2 (자기닫기 처리) ---
        private static Tag tagData2(String a, int b, String open, String close) {
            int e = a.indexOf(open, Math.max(b, 0));
            if (e <= -1) {
                return null;
            }
            int g = e + open.length();
            int h = a.indexOf(">", g);
            if (h < 0) {
                return null;
            }
            String attrs;
            if (h > 0 && a.charAt(h - 1) == '/') {
                attrs = a.substring(g, h - 1).trim();
                return new Tag("", attrs, e, h);
            }
            attrs = a.substring(g, h).trim();
            h++;
            int i = a.indexOf(close, h);
            if (i > -1) {
                return new Tag(a.substring(h, i), attrs, e, i + close.length());
            }
            return new Tag(a.substring(h), attrs, e, a.length());
        }

        // --- nexacro._getXMLTagData3 ("<Row" 처럼 뒤 공백 없는 여는 태그) ---
        private static Tag tagData3(String a, int b, String open, String close) {
            int e = a.indexOf(open, Math.max(b, 0));
            if (e <= -1) {
                return null;
            }
            int f = e + open.length();
            char at = (f < a.length()) ? a.charAt(f) : '\0';
            if (at == ' ') {
                int k = f + 1;
                int g = a.indexOf(">", k);
                if (g < 0) {
                    return null;
                }
                String attrs;
                if (g > 0 && a.charAt(g - 1) == '/') {
                    attrs = a.substring(k, g - 1).trim();
                    return new Tag("", attrs, e, g);
                }
                attrs = a.substring(k, g).trim();
                g++;
                int h = a.indexOf(close, g);
                if (h > -1) {
                    return new Tag(a.substring(g, h), attrs, e, h + close.length());
                }
                return new Tag(a.substring(g), attrs, e, a.length());
            } else if (at == '/') {
                int f2 = f + 1;
                if (f2 < a.length() && a.charAt(f2) == '>') {
                    return new Tag("", "", e, f2);
                }
                return null;
            } else {
                int e2 = e;
                if (e + 1 < a.length() && a.charAt(e + 1) == '>') {
                    e2 = e + 1;
                }
                int g = e2 + open.length();
                int h = a.indexOf(close, g);
                if (h > -1) {
                    return new Tag(a.substring(g, h), "", e2, h + close.length());
                }
                return new Tag(a.substring(g), "", e2, a.length());
            }
        }

        // --- nexacro._getXMLTagData4 ("/>" 로만 끝을 찾는다) ---
        private static Tag tagData4(String a, int b, String open) {
            int d = a.indexOf(open, Math.max(b, 0));
            if (d <= -1) {
                return null;
            }
            int e = d + open.length();
            int f = a.indexOf("/>", e);
            if (f > -1) {
                return new Tag("", a.substring(e, f).trim(), e, f + 2);
            }
            return new Tag("", a.substring(e).trim(), e, a.length());
        }

        private static String attrId(String attrs) {
            return attrData(attrs, "id");
        }

        // --- nexacro._getXMLAttributeData ---
        private static String attrData(String attrs, String name) {
            if (attrs == null) {
                return null;
            }
            int c = attrs.indexOf(name + "=\"");
            if (c <= -1) {
                return null;
            }
            int d = c + name.length() + 2;
            int e = attrs.indexOf("\"", d);
            return (e > -1) ? attrs.substring(d, e) : "";
        }

        private static final Pattern ENTITY = Pattern.compile("&#[0-9]+;|&[a-z]+;");

        /** nexacro._decodeXml — amp/quot/apos/lt/gt 외의 이름 엔티티는 삭제된다. */
        static String decodeXml(String v) {
            if (v == null || v.indexOf('&') < 0) {
                return v;
            }
            Matcher m = ENTITY.matcher(v);
            StringBuffer sb = new StringBuffer(v.length());
            while (m.find()) {
                String tok = m.group();
                String rep;
                if (tok.charAt(1) == '#') {
                    rep = String.valueOf((char) Integer.parseInt(tok.substring(2, tok.length() - 1)));
                } else {
                    String nm = tok.substring(1, tok.length() - 1);
                    switch (nm) {
                        case "amp":  rep = "&";  break;
                        case "quot": rep = "\""; break;
                        case "apos": rep = "'";  break;
                        case "lt":   rep = "<";  break;
                        case "gt":   rep = ">";  break;
                        default:     rep = "";   break; // 원본: 모르는 이름은 지운다
                    }
                }
                m.appendReplacement(sb, Matcher.quoteReplacement(rep));
            }
            m.appendTail(sb);
            return sb.toString();
        }

        /** JS parseInt(text)|0 — 숫자로 안 읽히면 0 이 된다. */
        private static int jsParseIntOr0(String v) {
            if (v == null) {
                return 0;
            }
            int i = 0;
            int n = v.length();
            while (i < n && Character.isWhitespace(v.charAt(i))) {
                i++;
            }
            int start = i;
            if (i < n && (v.charAt(i) == '+' || v.charAt(i) == '-')) {
                i++;
            }
            int digits = i;
            while (i < n && v.charAt(i) >= '0' && v.charAt(i) <= '9') {
                i++;
            }
            if (i == digits) {
                return 0; // NaN | 0
            }
            try {
                return Integer.parseInt(v.substring(start, i));
            } catch (NumberFormatException e) {
                return 0;
            }
        }

        /** _pTransactionItem.__deserializeXML + __deserializeXMLFromStr */
        static Result deserialize(String data) {
            Result res = new Result();
            res.errorCode = 0;
            res.errorMsg = "SUCCESS";

            if (data == null || data.isEmpty()) {
                res.errorCode = -1;
                res.errorMsg = "Stream Data is null!";
                return res;
            }
            // data.substr(0,10).toLowerCase().indexOf("<?xml") < 0
            String head10 = data.substring(0, Math.min(10, data.length())).toLowerCase();
            if (!head10.contains("<?xml")) {
                res.errorCode = -1;
                res.errorMsg = "invalid nexacro communication format";
                return res;
            }

            int m = data.indexOf("<Dataset ");
            String head = (m > -1) ? data.substring(0, m) : data;

            Tag p = tagData(head, 0, "<Parameters>", "</Parameters>");
            if (p != null) {
                int r = 0;
                Tag s = tagData2(p.content, r, "<Parameter ", "</Parameter>");
                while (s != null) {
                    r = s.next;
                    String id = attrId(s.attrs);
                    if (id != null && !id.isEmpty()) {
                        if ("ErrorCode".equals(id)) {
                            res.errorCode = jsParseIntOr0(s.content);
                        } else if ("ErrorMsg".equals(id)) {
                            res.errorMsg = decodeXml(s.content);
                        } else {
                            res.params.put(id, decodeXml(s.content));
                        }
                    }
                    s = tagData2(p.content, r, "<Parameter ", "</Parameter>");
                }
            }

            // datasetloadtype 기본값 "onsuccess" — 음수면 데이터셋을 아예 로드하지 않는다.
            if (res.errorCode <= -1) {
                return res;
            }

            int cursor = m;
            Tag af = tagData2(data, cursor, "<Dataset ", "</Dataset>");
            while (af != null) {
                cursor = af.next;
                String id = attrId(af.attrs);
                if (id != null && !id.isEmpty()) {
                    res.datasets.put(id, loadDataset(id, af.content));
                }
                af = tagData2(data, cursor, "<Dataset ", "</Dataset>");
            }
            return res;
        }

        /**
         * useclientlayout="true" 인 데이터셋(gds_menu, gds_myMenu)의 선언 컬럼.
         * 이 경우 클라이언트는 응답의 {@code <ColumnInfo>} 를 <b>완전히 무시</b>하고
         * 곧장 {@code indexOf("<Rows>")} 로 점프한다.
         */
        static Map<String, List<String>> clientLayout = new LinkedHashMap<>();

        /** _pDataset._loadFromXMLStr */
        private static List<Map<String, String>> loadDataset(String dsId, String body) {
            List<Map<String, String>> rows = new ArrayList<>();

            Map<String, Integer> colType = new LinkedHashMap<>();
            int afterColInfo = 0;

            List<String> declared = clientLayout.get(dsId);
            if (declared != null) {
                // useclientlayout=true: ColumnInfo 를 건너뛰고 xadl 선언 컬럼만 쓴다.
                for (String c : declared) {
                    colType.put(c, 1);
                }
            } else {
                // _setColInfoFromXMLStr
                Tag ci = tagData(body, 0, "<ColumnInfo>", "</ColumnInfo>");
                if (ci != null) {
                    afterColInfo = ci.next;
                    int f = 0;
                    while (true) {
                        Tag c = tagData4(ci.content, f, "<Column ");
                        if (c == null) {
                            break;
                        }
                        f = c.next;
                        String cid = attrId(c.attrs);
                        if (cid != null && !cid.isEmpty()) {
                            colType.put(cid, ntypeOf(attrData(c.attrs, "type")));
                        }
                    }
                }
            }

            int b = body.indexOf("<Rows>", afterColInfo);
            if (b <= -1) {
                return rows;
            }
            b += 6;

            // _loadRecordFromXMLStr
            while (true) {
                Tag rowTag = tagData3(body, b, "<Row", "</Row>");
                if (rowTag == null) {
                    break;
                }
                b = rowTag.next;
                String rowBody = rowTag.content;

                // update 행이면 <OrgRow> 를 잘라낸다 (원본과 동일).
                String rt = attrData(rowTag.attrs, "type");
                if (rt != null && !rt.isEmpty()
                        && Character.toUpperCase(rt.charAt(0)) == 'U') {
                    Tag org = tagData(rowBody, 0, "<OrgRow>", "</OrgRow>");
                    if (org != null) {
                        rowBody = rowBody.substring(0, org.start) + rowBody.substring(org.next);
                    }
                }

                Map<String, String> row = new LinkedHashMap<>();
                int t = 0;
                while (true) {
                    Tag col = tagData2(rowBody, t, "<Col ", "</Col>");
                    if (col == null) {
                        break;
                    }
                    t = col.next;
                    String cid = attrId(col.attrs);
                    Integer ntype = (cid == null) ? null : colType.get(cid);
                    if (ntype == null) {
                        continue; // 선언되지 않은 컬럼은 조용히 버려진다
                    }
                    // STRING(1)/variant(9) 만 _decodeXml 을 태운다.
                    row.put(cid, (ntype == 1 || ntype == 9) ? decodeXml(col.content) : col.content);
                }
                rows.add(row);
            }
            return rows;
        }

        /** nexacro.DataUtils._typeint */
        private static int ntypeOf(String type) {
            if (type == null) {
                return 1;
            }
            switch (type.toLowerCase()) {
                case "string":     return 1;
                case "int":        return 2;
                case "float":
                case "double":     return 3;
                case "decimal":
                case "bigdecimal": return 4;
                case "date":       return 5;
                case "time":       return 6;
                case "datetime":   return 7;
                case "blob":       return 8;
                case "variant":    return 9;
                default:           return 1;
            }
        }
    }
}
