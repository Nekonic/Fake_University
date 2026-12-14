package kr.ac.woosuk.nwas.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import kr.ac.woosuk.nwas.nexacro.NexacroColumn;

class FixtureRepositoryTest {

    private final FixtureRepository repo = new FixtureRepository();

    // ------------------------------------------------------------------ 컬럼 수

    @Test
    void columnCountsMatchTheObservedSchema() {
        assertEquals(84, FixtureRepository.USER_INFO_COLUMNS.size(), "gds_userInfo");
        assertEquals(72, FixtureRepository.DEPT_COLUMNS.size(), "gds_dept");
        assertEquals(43, FixtureRepository.CMMN_CODE_COLUMNS.size(), "gds_cmmnCode");
        assertEquals(4, FixtureRepository.MESSAGE_COLUMNS.size(), "gds_message");
        assertEquals(4, FixtureRepository.POPUP_COLUMNS.size(), "gds_popup");
        assertEquals(18, FixtureRepository.MULTI_LANG_COLUMNS.size(), "gds_multiLang");
        assertEquals(30, FixtureRepository.YEAR_COLUMNS.size(), "gds_year");
        assertEquals(4, FixtureRepository.OPEN_MENU_COLUMNS.size(), "gds_openMenu");
        assertEquals(2, FixtureRepository.MY_MENU_COLUMNS.size(), "gds_myMenu");
    }

    @Test
    void columnIdsAreUniqueWithinEveryDataset() {
        assertUniqueIds(FixtureRepository.USER_INFO_COLUMNS, "gds_userInfo");
        assertUniqueIds(FixtureRepository.DEPT_COLUMNS, "gds_dept");
        assertUniqueIds(FixtureRepository.CMMN_CODE_COLUMNS, "gds_cmmnCode");
        assertUniqueIds(FixtureRepository.MULTI_LANG_COLUMNS, "gds_multiLang");
        assertUniqueIds(FixtureRepository.YEAR_COLUMNS, "gds_year");
        assertUniqueIds(FixtureRepository.NOTICE_COLUMNS, "ds_notice");
        assertUniqueIds(FixtureRepository.SUUP_COLUMNS, "ds_list(suup)");
        assertUniqueIds(FixtureRepository.SCHEDULE_COLUMNS, "ds_list(schedule)");
    }

    // ------------------------------------------------------------------ gds_userInfo

    @Test
    void userInfoRowFillsEveryColumnWithSyntheticValues() {
        Map<String, Object> u = repo.userInfo("20240001");

        assertEquals(84, u.size());
        assertEquals(idsOf(FixtureRepository.USER_INFO_COLUMNS), new LinkedHashSet<>(u.keySet()));

        assertEquals("홍길동", u.get("userNm"));
        assertEquals("20240001", u.get("loginId"));
        assertEquals("20240001", u.get("userId"));
        assertEquals("20240001", u.get("empno"));
        assertEquals("CC00501", u.get("userDivRcd"));
        assertEquals("학생", u.get("userDivRcdNm"));
        assertEquals("컴퓨터소프트웨어공학과", u.get("deptNm"));
        assertEquals("student@example.ac.kr", u.get("email"));
        assertEquals("127.0.0.1", u.get("connectIp"));
        // 명백한 더미 — 실제 형식만 흉내낸 0 문자열
        assertEquals("000000-0000000", u.get("ssn"));
        assertEquals("010-0000-0000", u.get("mbtlnum"));

        // TopFrame.fn_set 이 관리자/전환 버튼 생성 여부를 판단하는 플래그
        assertEquals("N", u.get("managerAt"));
        assertEquals("N", u.get("multiSclipst"));
        assertEquals("N", u.get("ctsAt"));
        assertEquals("N", u.get("mandateAt"));
    }

    @Test
    void userInfoFallsBackToDemoStudentNumber() {
        assertEquals("20240001", repo.userInfo(null).get("loginId"));
        assertEquals("20240001", repo.userInfo("   ").get("loginId"));
        assertEquals("20249999", repo.userInfo("20249999").get("empno"));
    }

    // ------------------------------------------------------------------ gds_dept

    @Test
    void deptRowFillsEveryColumn() {
        Map<String, Object> d = repo.deptInfo();
        assertEquals(72, d.size());
        assertEquals(idsOf(FixtureRepository.DEPT_COLUMNS), new LinkedHashSet<>(d.keySet()));
        assertEquals("컴퓨터소프트웨어공학과", d.get("deptNm"));
        assertEquals("IT공과대학", d.get("ogNm"));
    }

    // ------------------------------------------------------------------ gds_cmmnCode

    @Test
    void commonCodesAreQueryableByCodeIdWithUcodeAndCodenm() {
        List<Map<String, Object>> codes = repo.commonCodes();
        assertTrue(codes.size() >= 300 && codes.size() <= 500,
                "요구 범위 300~500행, 실제=" + codes.size());

        Set<String> pairs = new HashSet<>();
        for (Map<String, Object> r : codes) {
            assertEquals(43, r.size());
            // comForm.__gfn_commonCodeToObjectMapping 의 기본 필터/컬럼
            assertEquals("CMN_CODE", r.get("codeType"));
            assertFalse(String.valueOf(r.get("codeId")).isEmpty());
            assertFalse(String.valueOf(r.get("ucode")).isEmpty());
            assertFalse(String.valueOf(r.get("codenm")).isEmpty());
            assertTrue(pairs.add(r.get("codeId") + "|" + r.get("ucode")),
                    "duplicate code: " + r.get("codeId") + "|" + r.get("ucode"));
        }

        assertEquals(5, countByCodeId(codes, "CC005"), "사용자구분");
        assertEquals(4, countByCodeId(codes, "SMT"), "학기");
        assertEquals(7, countByCodeId(codes, "WEEK"), "요일");
        assertTrue(codes.stream().anyMatch(r -> "CC005".equals(r.get("codeId"))
                && "CC00501".equals(r.get("ucode")) && "학생".equals(r.get("codenm"))));
    }

    // ------------------------------------------------------------------ gds_message

    @Test
    void messageCatalogueCoversTheCodesTheFramesLookUp() {
        List<Map<String, Object>> msgs = repo.messages();
        assertEquals(100, msgs.size());

        Set<String> codes = new HashSet<>();
        for (Map<String, Object> r : msgs) {
            assertEquals(4, r.size());
            assertTrue(codes.add((String) r.get("msgCd")), "duplicate msgCd: " + r.get("msgCd"));
            assertFalse(String.valueOf(r.get("msg")).isEmpty());
            assertFalse(String.valueOf(r.get("kndNm")).isEmpty());
        }
        // MDIFrame 이 gfn_confirmMsg 로 조회하는 두 코드
        assertTrue(codes.contains("탭전체닫기"));
        assertTrue(codes.contains("수정취소"));
    }

    // ------------------------------------------------------------------ gds_popup

    @Test
    void popupRegistryResolvesTheCodesTheFramesUse() {
        List<Map<String, Object>> popups = repo.popups();
        assertTrue(popups.size() >= 50 && popups.size() <= 100, "요구 범위 50~100행, 실제=" + popups.size());

        Set<String> codes = new HashSet<>();
        for (Map<String, Object> r : popups) {
            assertEquals(4, r.size());
            assertTrue(codes.add((String) r.get("popupCd")), "duplicate popupCd: " + r.get("popupCd"));
            assertTrue(String.valueOf(r.get("url")).contains("::"),
                    "url 은 'ns::form.xfdl' 형식이어야 한다: " + r.get("url"));
        }
        for (String required : new String[] {
                "CMM_PPUP_SMS_P00", "CMM_PPUP_KAKAO_P00", "CMM_PPUP_EMAIL_P00",
                "CMM_PPUP_CHNG_P01", "CMM_PPUP_SWCH_P01", "CMM_PPUP_SWCH_P02",
                "CMM_PPUP_SYST_SCH_P01"}) {
            assertTrue(codes.contains(required), "missing popupCd: " + required);
        }
    }

    // ------------------------------------------------------------------ gds_multiLang

    @Test
    void multiLangKeysFollowTheLookupFormat() {
        List<Map<String, Object>> rows = repo.multiLang();
        assertTrue(rows.size() >= 50 && rows.size() <= 120, "요구 범위 50~100행 내외, 실제=" + rows.size());

        for (Map<String, Object> r : rows) {
            assertEquals(18, r.size());
            String langCd = (String) r.get("langCd");
            // gfn_getCmmMultiLang: knd + "_" + progrmId + "_" + 공백 제거된 원문
            assertTrue(langCd.startsWith("W_CMM_LANG_"), langCd);
            assertFalse(langCd.contains(" "), "키에는 공백이 없어야 한다: " + langCd);
            // ko 상태에서 화면 문구가 바뀌지 않도록 lang 은 한국어 원문 그대로
            assertEquals(r.get("korean"), r.get("lang"));
        }
        assertTrue(rows.stream().anyMatch(r -> "W_CMM_LANG_로그아웃".equals(r.get("langCd"))));
    }

    // ------------------------------------------------------------------ gds_year

    @Test
    void yearsCoverSevenAcademicYearsTimesFourSemesters() {
        List<Map<String, Object>> years = repo.years();
        assertEquals(28, years.size());

        Set<String> yearValues = new LinkedHashSet<>();
        Set<String> smtValues = new LinkedHashSet<>();
        int current = 0;
        for (Map<String, Object> r : years) {
            assertEquals(30, r.size());
            yearValues.add((String) r.get("year"));
            smtValues.add((String) r.get("smtRcd"));
            assertEquals(8, String.valueOf(r.get("stDt")).length());
            assertEquals(8, String.valueOf(r.get("endDt")).length());
            if ("Y".equals(r.get("isPeriod"))) {
                current++;
            }
        }
        assertEquals(7, yearValues.size());
        assertTrue(yearValues.contains("2020") && yearValues.contains("2026"));
        assertEquals(Set.of("10", "11", "20", "21"), new HashSet<>(smtValues));
        assertEquals(1, current, "현재 학기는 정확히 1건이어야 한다");
    }

    // ------------------------------------------------------------------ 포틀릿

    @Test
    void noticesCarryTheColumnsThePortletActuallyBinds() {
        List<Map<String, Object>> notices = repo.haksaNotices();
        assertEquals(20, notices.size());
        for (Map<String, Object> r : notices) {
            assertEquals(9, r.size());
            assertFalse(String.valueOf(r.get("title")).isEmpty());
            assertTrue(String.valueOf(r.get("inpDate")).matches("\\d{4}-\\d{2}-\\d{2}"));
            // 원본 결함 보정: ColumnInfo 에 없지만 셀 클릭 핸들러가 읽는 컬럼
            assertTrue(r.containsKey("linkUrl"));
        }
    }

    @Test
    void suupListHasSixCourses() {
        List<Map<String, Object>> list = repo.suupList();
        assertEquals(6, list.size());
        for (Map<String, Object> r : list) {
            assertEquals(8, r.size());
            assertFalse(String.valueOf(r.get("sbNm")).isEmpty());
            assertFalse(String.valueOf(r.get("prof")).isEmpty());
            assertTrue(String.valueOf(r.get("pnt")).matches("\\d+"));
        }
        assertEquals("DECIMAL", byId(FixtureRepository.SUUP_COLUMNS, "pnt").getType());
    }

    @Test
    void scheduleCarriesPeriodAndTitleForTheGrid() {
        List<Map<String, Object>> list = repo.haksaSchedule();
        assertEquals(15, list.size());
        for (Map<String, Object> r : list) {
            assertEquals(23, r.size());
            assertTrue(String.valueOf(r.get("sdate")).matches("2026\\d{4}"));
            assertTrue(String.valueOf(r.get("edate")).matches("202[67]\\d{4}"));
            // 원본 결함 보정: grd_list 가 바인딩하지만 ColumnInfo 에 없던 두 컬럼
            assertFalse(String.valueOf(r.get("period")).isEmpty());
            assertFalse(String.valueOf(r.get("title")).isEmpty());
            assertEquals(r.get("subject"), r.get("title"));
        }
    }

    @Test
    void scheduleCanBeFilteredByYearAndMonth() {
        List<Map<String, Object>> september = repo.haksaSchedule("2026", "9");
        assertFalse(september.isEmpty());
        for (Map<String, Object> r : september) {
            String sdate = (String) r.get("sdate");
            String edate = (String) r.get("edate");
            assertTrue(sdate.compareTo("20260931") <= 0 && edate.compareTo("20260901") >= 0,
                    sdate + "~" + edate);
        }
        assertEquals(1, september.get(0).get("rowListNum"), "필터 후 행번호는 1부터 다시 매긴다");
        assertEquals(15, repo.haksaSchedule(null, null).size(), "조건이 없으면 전체");
    }

    @Test
    void myMenuEntriesPointAtRealMenuRows() {
        MenuRepository menus = new MenuRepository();
        List<Map<String, Object>> my = repo.myMenus();
        assertFalse(my.isEmpty());
        for (Map<String, Object> r : my) {
            assertEquals(2, r.size());
            String seq = (String) r.get("menuSeq");
            Map<String, Object> menu = menus.findByMenuSeq(seq);
            assertNotNull(menu, "즐겨찾기가 존재하지 않는 메뉴를 가리킨다: " + seq);
            assertEquals(menu.get("menuNm"), r.get("menuNm"));
        }
    }

    // ------------------------------------------------------------------ 헬퍼

    private static void assertUniqueIds(List<NexacroColumn> cols, String label) {
        Set<String> seen = new LinkedHashSet<>();
        for (NexacroColumn c : cols) {
            assertTrue(seen.add(c.getId()), label + " duplicate column: " + c.getId());
        }
    }

    private static Set<String> idsOf(List<NexacroColumn> cols) {
        Set<String> ids = new LinkedHashSet<>();
        for (NexacroColumn c : cols) {
            ids.add(c.getId());
        }
        return ids;
    }

    private static NexacroColumn byId(List<NexacroColumn> cols, String id) {
        for (NexacroColumn c : cols) {
            if (c.getId().equals(id)) {
                return c;
            }
        }
        throw new IllegalArgumentException(id);
    }

    private static long countByCodeId(List<Map<String, Object>> codes, String codeId) {
        long n = 0;
        for (Map<String, Object> r : codes) {
            if (codeId.equals(r.get("codeId"))) {
                n++;
            }
        }
        return n;
    }
}
