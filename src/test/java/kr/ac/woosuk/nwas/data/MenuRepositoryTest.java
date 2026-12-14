package kr.ac.woosuk.nwas.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import kr.ac.woosuk.nwas.nexacro.NexacroColumn;

class MenuRepositoryTest {

    private final MenuRepository repo = new MenuRepository();

    @Test
    void loadsAllOneHundredThirtyTwoRows() {
        assertEquals(132, repo.findAll().size());
    }

    @Test
    void columnDefinitionMatchesGdsMenuSchema() {
        List<String> ids = new ArrayList<>();
        for (NexacroColumn c : MenuRepository.COLUMNS) {
            ids.add(c.getId());
        }
        assertEquals(22, ids.size());
        assertEquals(List.of(
                "menuSeq", "upperMenuSeq", "topMenuSeq", "menuNm", "menuUrl", "menuPath", "lvl",
                "authorAtAdmin", "authorAtList", "authorAtNew", "authorAtWrite", "authorAtDelete",
                "authorAtExcel", "authorAtPrint", "smsUseAt", "mssageUseAt", "emailUseAt", "sysCd",
                "personalInfoLog", "chkSessionAt", "paramtr", "folderYn"), ids);
        assertEquals("INT", byId("lvl").getType());
    }

    @Test
    void everyRowHasExactlyTheDeclaredColumnsInOrder() {
        Set<String> expected = new LinkedHashSet<>();
        for (NexacroColumn c : MenuRepository.COLUMNS) {
            expected.add(c.getId());
        }
        for (Map<String, Object> row : repo.findAll()) {
            assertEquals(22, row.size());
            assertEquals(expected, row.keySet());
        }
    }

    /**
     * LeftFrame 은 {@code folderYn != null} 을 폴더 판정에 쓴다.
     * 리프에서 빈 문자열을 내보내면 모든 메뉴 클릭이 접기/펴기로 흡수되어 화면이 안 열린다.
     */
    @Test
    void leafRowsHaveNullFolderYnAndFolderRowsHaveNoUrl() {
        int folders = 0;
        int leaves = 0;
        for (Map<String, Object> row : repo.findAll()) {
            Object folderYn = row.get("folderYn");
            String menuUrl = (String) row.get("menuUrl");
            if (folderYn == null) {
                leaves++;
                assertNotNull(menuUrl, "leaf must carry a menuUrl: " + row.get("menuNm"));
                assertFalse(menuUrl.isEmpty(), "leaf must carry a menuUrl: " + row.get("menuNm"));
            } else {
                folders++;
                assertEquals("0", folderYn, "폴더는 collapse 상태 '0' 으로 시작한다");
                assertTrue(menuUrl == null || menuUrl.isEmpty(),
                        "folder must not carry a menuUrl: " + row.get("menuNm"));
            }
        }
        assertEquals(32, folders);
        assertEquals(100, leaves);
    }

    /** TopFrame.fn_set 의 {@code lvl < 3 && menuSeq != '6361'} 필터는 정확히 1건(5713)만 남긴다. */
    @Test
    void topFrameTabFilterYieldsOnlyStudentServices() {
        List<Map<String, Object>> tabs = new ArrayList<>();
        for (Map<String, Object> row : repo.findAll()) {
            if ((Integer) row.get("lvl") < 3 && !"6361".equals(row.get("menuSeq"))) {
                tabs.add(row);
            }
        }
        assertEquals(1, tabs.size());
        assertEquals("5713", tabs.get(0).get("menuSeq"));
        assertEquals("학생서비스", tabs.get(0).get("menuNm"));
    }

    @Test
    void levelsMatchTheOriginalDistribution() {
        int[] counts = new int[8];
        for (Map<String, Object> row : repo.findAll()) {
            counts[(Integer) row.get("lvl")]++;
        }
        assertEquals(2, counts[2]);
        assertEquals(7, counts[3]);
        assertEquals(33, counts[4]);
        assertEquals(90, counts[5]);
    }

    @Test
    void menuPathIsABreadcrumbOfAncestorNames() {
        Map<String, Object> row = repo.findByMenuSeq("6163");
        assertNotNull(row);
        assertEquals("수강신청", row.get("menuNm"));
        assertEquals("hak/ccr::extCcrCTlsnReqForStud.xfdl", row.get("menuUrl"));
        assertEquals("학생서비스>학부학사>수강>수강신청", row.get("menuPath"));
        assertNull(row.get("folderYn"), "리프이므로 folderYn 은 null");
    }

    @Test
    void studentAuthorityDefaultsAreApplied() {
        Map<String, Object> row = repo.findByMenuSeq("6163");
        assertNotNull(row);
        assertEquals("N", row.get("authorAtAdmin"));
        assertEquals("Y", row.get("authorAtList"));
        assertEquals("N", row.get("personalInfoLog"));
        assertEquals("Y", row.get("chkSessionAt"));
        assertEquals("", row.get("paramtr"));
        assertEquals("CB001CCR", row.get("sysCd"));
    }

    @Test
    void menuSeqIsUniqueAndTopMenuSeqResolves() {
        Set<String> seen = new LinkedHashSet<>();
        for (Map<String, Object> row : repo.findAll()) {
            assertTrue(seen.add((String) row.get("menuSeq")), "duplicate menuSeq: " + row.get("menuSeq"));
        }
        for (Map<String, Object> row : repo.findAll()) {
            String top = (String) row.get("topMenuSeq");
            assertTrue(seen.contains(top), "dangling topMenuSeq: " + top);
        }
        assertTrue(seen.contains("5713"));
        assertTrue(seen.contains("6361"));
    }

    @Test
    void unknownMenuSeqReturnsNull() {
        assertNull(repo.findByMenuSeq("999999"));
        assertNull(repo.findByMenuSeq(null));
    }

    private static NexacroColumn byId(String id) {
        for (NexacroColumn c : MenuRepository.COLUMNS) {
            if (c.getId().equals(id)) {
                return c;
            }
        }
        throw new IllegalArgumentException(id);
    }
}
