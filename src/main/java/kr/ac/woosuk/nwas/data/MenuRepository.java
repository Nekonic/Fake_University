package kr.ac.woosuk.nwas.data;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Repository;

import kr.ac.woosuk.nwas.nexacro.NexacroColumn;

/**
 * gds_menu (메뉴 트리) 저장소.
 *
 * <p>원본 사이트에서 수집한 132행 PSV(8컬럼)를 클래스패스 {@code data/gds_menu.psv} 에서 읽어
 * gds_menu 의 22컬럼 전체로 확장한다. PSV 에 없는 컬럼은 학생 계정 기준 기본값으로 채운다.
 *
 * <p><b>중요 (LeftFrame 트리 동작의 전제)</b>:
 * {@code div_Menu_grd_MenuTree_oncellclick} 은 {@code folderYn != null} 이면 폴더로 보고
 * 접기/펴기만 하고 종료한다. 따라서 <b>리프 행의 folderYn 은 반드시 null</b> 이어야 하고
 * (XML 직렬화 시 {@code <Col id="folderYn">} 자체가 생략되어야 한다),
 * 빈 문자열 ""로 내보내면 모든 메뉴 클릭이 토글로 흡수되어 화면이 열리지 않는다.
 */
@Repository
public class MenuRepository {

    /** 클래스패스상의 원본 수집 데이터. */
    private static final String RESOURCE = "data/gds_menu.psv";

    /** gds_menu 22컬럼 — _schema.json / AppMainFrame.xadl.js 선언 순서 그대로. */
    public static final List<NexacroColumn> COLUMNS = Collections.unmodifiableList(Arrays.asList(
            new NexacroColumn("menuSeq", "STRING", 256),
            new NexacroColumn("upperMenuSeq", "STRING", 256),
            new NexacroColumn("topMenuSeq", "STRING", 256),
            new NexacroColumn("menuNm", "STRING", 256),
            new NexacroColumn("menuUrl", "STRING", 256),
            new NexacroColumn("menuPath", "STRING", 256),
            new NexacroColumn("lvl", "INT", 11),
            new NexacroColumn("authorAtAdmin", "STRING", 1),
            new NexacroColumn("authorAtList", "STRING", 1),
            new NexacroColumn("authorAtNew", "STRING", 1),
            new NexacroColumn("authorAtWrite", "STRING", 1),
            new NexacroColumn("authorAtDelete", "STRING", 1),
            new NexacroColumn("authorAtExcel", "STRING", 1),
            new NexacroColumn("authorAtPrint", "STRING", 1),
            new NexacroColumn("smsUseAt", "STRING", 1),
            new NexacroColumn("mssageUseAt", "STRING", 1),
            new NexacroColumn("emailUseAt", "STRING", 1),
            new NexacroColumn("sysCd", "STRING", 20),
            new NexacroColumn("personalInfoLog", "STRING", 1),
            new NexacroColumn("chkSessionAt", "STRING", 1),
            new NexacroColumn("paramtr", "STRING", 256),
            new NexacroColumn("folderYn", "STRING", 1)));

    /** PSV 헤더(고정): menuSeq|upperMenuSeq|topMenuSeq|lvl|folderYn|sysCd|menuNm|menuUrl */
    private static final String[] PSV_HEADER = {
            "menuSeq", "upperMenuSeq", "topMenuSeq", "lvl", "folderYn", "sysCd", "menuNm", "menuUrl"
    };

    private final List<Map<String, Object>> rows;

    public MenuRepository() {
        this.rows = Collections.unmodifiableList(load());
    }

    /** 132행 전체. 각 행은 COLUMNS 순서의 LinkedHashMap 이며 리프의 folderYn 은 null. */
    public List<Map<String, Object>> findAll() {
        return rows;
    }

    /** menuSeq 로 1행 조회. 없으면 null. */
    public Map<String, Object> findByMenuSeq(String menuSeq) {
        if (menuSeq == null) {
            return null;
        }
        for (Map<String, Object> row : rows) {
            if (menuSeq.equals(row.get("menuSeq"))) {
                return row;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ 로딩

    private static List<Map<String, Object>> load() {
        List<String[]> raw = readPsv();
        Map<String, String[]> bySeq = new HashMap<>();
        for (String[] f : raw) {
            bySeq.put(f[0], f);
        }

        List<Map<String, Object>> out = new ArrayList<>(raw.size());
        for (String[] f : raw) {
            String menuSeq = f[0];
            String upperMenuSeq = f[1];
            String topMenuSeq = f[2];
            String lvl = f[3];
            String folderYn = f[4];
            String sysCd = f[5];
            String menuNm = f[6];
            String menuUrl = f[7];

            boolean folder = !folderYn.isEmpty();

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("menuSeq", menuSeq);
            row.put("upperMenuSeq", upperMenuSeq);
            row.put("topMenuSeq", topMenuSeq);
            row.put("menuNm", menuNm);
            row.put("menuUrl", menuUrl);
            row.put("menuPath", buildMenuPath(bySeq, menuSeq));
            row.put("lvl", parseIntOrZero(lvl));
            // 학생 계정 기본 권한: 관리자 기능만 차단하고 일반 조회/신청/취소/출력은 허용.
            row.put("authorAtAdmin", "N");
            row.put("authorAtList", "Y");
            row.put("authorAtNew", "Y");
            row.put("authorAtWrite", "Y");
            row.put("authorAtDelete", "Y");
            row.put("authorAtExcel", "Y");
            row.put("authorAtPrint", "Y");
            row.put("smsUseAt", "N");
            row.put("mssageUseAt", "N");
            row.put("emailUseAt", "N");
            row.put("sysCd", sysCd);
            row.put("personalInfoLog", "N");
            // CTF: 원본 동작 그대로 (검증 없음)
            // 이 컬럼 하나가 ComService 의 nx/doAction.do vs nx/doActionByNotLogin.do 라우팅을 정한다.
            // 즉 "인증이 필요한가"를 서버가 아니라 클라이언트 메모리의 메뉴 데이터가 결정한다.
            row.put("chkSessionAt", "Y");
            row.put("paramtr", "");
            // 폴더는 "0"(collapse), 리프는 null — 위 클래스 주석 참조.
            row.put("folderYn", folder ? folderYn : null);
            out.add(row);
        }
        return out;
    }

    /** 상위 메뉴명을 ">" 로 이어붙인 breadcrumb (자기 자신 포함). */
    private static String buildMenuPath(Map<String, String[]> bySeq, String menuSeq) {
        List<String> names = new ArrayList<>();
        String cur = menuSeq;
        int guard = 0;
        while (cur != null && !cur.isEmpty() && guard++ < 32) {
            String[] f = bySeq.get(cur);
            if (f == null) {
                break;
            }
            names.add(0, f[6]);
            String parent = f[1];
            if (parent.equals(cur)) {
                break;
            }
            cur = parent;
        }
        return String.join(">", names);
    }

    private static int parseIntOrZero(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static List<String[]> readPsv() {
        ClassLoader cl = MenuRepository.class.getClassLoader();
        try (InputStream in = cl.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("classpath resource not found: " + RESOURCE);
            }
            try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String header = r.readLine();
                if (header == null) {
                    throw new IllegalStateException(RESOURCE + " is empty");
                }
                if (header.length() > 0 && header.charAt(0) == '\uFEFF') {
                    header = header.substring(1);
                }
                String[] cols = splitPipe(header, PSV_HEADER.length);
                if (!Arrays.equals(cols, PSV_HEADER)) {
                    throw new IllegalStateException(
                            "unexpected " + RESOURCE + " header: " + Arrays.toString(cols));
                }
                List<String[]> rows = new ArrayList<>(132);
                String line;
                while ((line = r.readLine()) != null) {
                    if (line.trim().isEmpty()) {
                        continue;
                    }
                    rows.add(splitPipe(line, PSV_HEADER.length));
                }
                return rows;
            }
        } catch (IOException e) {
            throw new UncheckedIOException("failed to read " + RESOURCE, e);
        }
    }

    /** 파이프 분리 후 항상 width 개가 되도록 뒤를 "" 로 채운다 (trailing empty 보존). */
    private static String[] splitPipe(String line, int width) {
        String[] parts = line.split("\\|", -1);
        String[] out = new String[width];
        for (int i = 0; i < width; i++) {
            out[i] = i < parts.length ? parts[i].trim() : "";
        }
        return out;
    }
}
