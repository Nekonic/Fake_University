package kr.ac.woosuk.nwas.nexacro;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Nexacro Dataset 1개 (컬럼 정의 + 행 목록).
 *
 * <p><b>NULL 규약 — 이 클래스의 가장 중요한 계약.</b>
 * 행 Map 에 컬럼 키가 <b>없거나 값이 {@code null}</b> 이면
 * {@link NexacroXmlWriter} 는 해당 {@code <Col>} 요소를 <b>통째로 생략</b>한다.
 * 빈 문자열 {@code ""} 은 {@code <Col id="x" />} 로 출력된다.
 * 클라이언트에서 전자는 {@code undefined}, 후자는 {@code ""} 로 읽힌다.
 *
 * <p>이 차이가 실제로 화면을 죽이는 지점:
 * {@code gds_menu} 리프 행의 {@code folderYn} 은 반드시 생략(null)해야 한다.
 * LeftFrame 의 {@code oncellclick} 이 {@code folderYn != null} 이면 폴더 토글로 처리하고
 * 즉시 return 하므로, {@code ""} 로 내보내면 메뉴 클릭이 전부 먹히지 않는다.
 * 따라서 리프 행 Map 에서는 {@code folderYn} 키를 넣지 않으면 된다.
 *
 * <p>행 Map 에 컬럼 목록에 없는 키가 섞여 있으면 조용히 무시된다
 * (원본 클라이언트도 선언되지 않은 {@code <Col id>} 를 버린다).
 */
public class NexacroDataset {

    private final String id;
    private final List<NexacroColumn> columns;
    private final Map<String, NexacroColumn> columnById;
    private final List<Map<String, Object>> rows = new ArrayList<>();

    public NexacroDataset(String id, List<NexacroColumn> columns) {
        if (id == null || id.trim().isEmpty()) {
            throw new IllegalArgumentException("NexacroDataset id must not be blank");
        }
        if (columns == null) {
            throw new IllegalArgumentException("NexacroDataset columns must not be null");
        }
        this.id = id.trim();
        this.columns = Collections.unmodifiableList(new ArrayList<>(columns));

        Map<String, NexacroColumn> byId = new LinkedHashMap<>();
        for (NexacroColumn c : this.columns) {
            // 원본 _addColumn 과 동일: 같은 id 가 중복되면 뒤에 온 것은 무시된다.
            byId.putIfAbsent(c.getId(), c);
        }
        this.columnById = Collections.unmodifiableMap(byId);
    }

    /** 행 1개 추가. 키가 없거나 값이 null 인 컬럼은 {@code <Col>} 자체가 생략된다. */
    public NexacroDataset addRow(Map<String, Object> values) {
        rows.add(values == null ? new LinkedHashMap<>() : new LinkedHashMap<>(values));
        return this;
    }

    /** 행 여러 개 추가. */
    public NexacroDataset addRows(List<Map<String, Object>> newRows) {
        if (newRows != null) {
            for (Map<String, Object> r : newRows) {
                addRow(r);
            }
        }
        return this;
    }

    public String getId() {
        return id;
    }

    public List<NexacroColumn> getColumns() {
        return columns;
    }

    public List<Map<String, Object>> getRows() {
        return Collections.unmodifiableList(rows);
    }

    /** 컬럼 id 로 정의 조회. 없으면 null. */
    public NexacroColumn column(String columnId) {
        return columnById.get(columnId);
    }

    public int getRowCount() {
        return rows.size();
    }

    /** 컬럼 정의만 같고 행이 비어 있는 데이터셋을 만든다. */
    public static NexacroDataset empty(String id, List<NexacroColumn> columns) {
        return new NexacroDataset(id, columns);
    }

    /** 컬럼 정의 + 행을 한 번에. */
    public static NexacroDataset of(String id, List<NexacroColumn> columns,
                                    Collection<Map<String, Object>> rows) {
        NexacroDataset ds = new NexacroDataset(id, columns);
        if (rows != null) {
            ds.addRows(new ArrayList<>(rows));
        }
        return ds;
    }

    @Override
    public String toString() {
        return "NexacroDataset{" + id + ", cols=" + columns.size() + ", rows=" + rows.size() + "}";
    }
}
