package kr.ac.woosuk.nwas.nexacro;

import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Nexacro Dataset 의 컬럼 1개 정의.
 *
 * <p>원본 런타임({@code nexacro.DataUtils}, CompBase.js)의 타입 테이블을 그대로 옮겼다.
 * <pre>
 * _typeint      : string=1 int=2 float=3 double=3 decimal=4 bigdecimal=4
 *                 date=5 time=6 datetime=7 blob=8 variant=9
 * _default_sizes: [8, 256, 4, 8, 16, 6, 9, 17, 256, 0]   // 인덱스 = ntype
 * </pre>
 *
 * <p>타입 이름 판정은 원본과 동일하게 <b>대소문자 무관</b>이며, 알 수 없는 이름은
 * 조용히 STRING(1) 로 강등된다({@code _addColumn} 동작). size 가 0 이하이면
 * ntype 별 기본 크기가 적용된다.
 *
 * <p>ntype 1(string) / 9(variant) 만 값 직렬화 시 XML 이스케이프 대상이다.
 * 원본 {@code _pDataset._saveXML} 은 INT/FLOAT/DECIMAL/DATE/TIME/DATETIME 값에
 * {@code nexacro._encodeXml} 을 적용하지 않는다.
 */
public class NexacroColumn {

    /** ntype 상수 (nexacro.DataUtils._typeint). */
    public static final int NTYPE_STRING = 1;
    public static final int NTYPE_INT = 2;
    public static final int NTYPE_FLOAT = 3;
    public static final int NTYPE_DECIMAL = 4;
    public static final int NTYPE_DATE = 5;
    public static final int NTYPE_TIME = 6;
    public static final int NTYPE_DATETIME = 7;
    public static final int NTYPE_BLOB = 8;
    public static final int NTYPE_VARIANT = 9;

    /** nexacro.DataUtils._default_sizes — 인덱스가 ntype 이다. */
    private static final int[] DEFAULT_SIZES = {8, 256, 4, 8, 16, 6, 9, 17, 256, 0};

    /** nexacro.DataUtils._typeint 그대로. */
    private static final Map<String, Integer> TYPE_INT;

    static {
        Map<String, Integer> m = new HashMap<>();
        m.put("string", NTYPE_STRING);
        m.put("int", NTYPE_INT);
        m.put("float", NTYPE_FLOAT);
        m.put("double", NTYPE_FLOAT);
        m.put("decimal", NTYPE_DECIMAL);
        m.put("bigdecimal", NTYPE_DECIMAL);
        m.put("date", NTYPE_DATE);
        m.put("time", NTYPE_TIME);
        m.put("datetime", NTYPE_DATETIME);
        m.put("blob", NTYPE_BLOB);
        m.put("variant", NTYPE_VARIANT);
        TYPE_INT = Collections.unmodifiableMap(m);
    }

    private final String id;
    private final String type;
    private final int size;
    private final int ntype;

    /**
     * @param id   컬럼 id. null/빈 값 금지 — 원본 파서가 {@code id="} 로 컬럼을 식별한다.
     * @param type "STRING", "INT", "DECIMAL", "DATE" 등. 대소문자 무관.
     *             알 수 없는 이름은 STRING 으로 강등된다.
     * @param size 0 이하이면 타입별 기본값이 적용된다.
     */
    public NexacroColumn(String id, String type, int size) {
        if (id == null || id.trim().isEmpty()) {
            throw new IllegalArgumentException("NexacroColumn id must not be blank");
        }
        this.id = id.trim();

        String t = (type == null) ? "" : type.trim();
        Integer resolved = TYPE_INT.get(t.toLowerCase(Locale.ROOT));
        if (resolved == null) {
            // 원본 _addColumn 과 동일: 알 수 없는 타입은 조용히 STRING 으로 떨어진다.
            this.ntype = NTYPE_STRING;
            this.type = "STRING";
        } else {
            this.ntype = resolved;
            this.type = t;
        }

        this.size = (size > 0) ? size : DEFAULT_SIZES[this.ntype];
    }

    /** {@link #declared} 전용 — type/size 를 정규화하지 않고 그대로 보관한다. */
    private NexacroColumn(String id, String type, int size, int ntype) {
        this.id = id;
        this.type = type;
        this.size = size;
        this.ntype = ntype;
    }

    /**
     * 원본 화면이 선언한 {@code type}/{@code size} 를 <b>글자 그대로</b> 내보내는 컬럼.
     *
     * <p>원본 xfdl 의 ColumnInfo 에는 {@code type="undefined" size="0"} 처럼 런타임 타입
     * 테이블에 없는 선언이 섞여 있다. 3-인자 생성자는 이것을 원본 {@code _addColumn} 과
     * 똑같이 STRING/256 으로 강등하는데, 그러면 <b>응답 ColumnInfo 바이트가 원본과 달라진다</b>.
     * 클라이언트는 어차피 받은 자리에서 다시 강등하므로 화면 동작은 같지만, 이 복제본은
     * 수집분과 바이트 단위로 대조되므로 선언을 그대로 실어야 한다.
     *
     * <p>{@link #getNtype()} 만은 3-인자 생성자와 동일하게 해석한다 — 값 직렬화와
     * 이스케이프 판정({@link #isTextType()})은 런타임 타입을 따라야 하기 때문이다.
     *
     * @param size 그대로 출력된다. {@code 0} 도 허용한다(원본에 {@code size="0"} 이 있다).
     */
    public static NexacroColumn declared(String id, String type, int size) {
        if (id == null || id.trim().isEmpty()) {
            throw new IllegalArgumentException("NexacroColumn id must not be blank");
        }
        String t = (type == null) ? "" : type.trim();
        Integer resolved = TYPE_INT.get(t.toLowerCase(Locale.ROOT));
        int nt = (resolved == null) ? NTYPE_STRING : resolved;
        return new NexacroColumn(id.trim(), t, Math.max(size, 0), nt);
    }

    public String getId() {
        return id;
    }

    /** ColumnInfo 에 그대로 출력되는 타입 문자열. */
    public String getType() {
        return type;
    }

    public int getSize() {
        return size;
    }

    /** nexacro.DataUtils._typeint 로 해석된 내부 타입 번호. */
    public int getNtype() {
        return ntype;
    }

    /**
     * 값 직렬화 시 XML 이스케이프를 적용해야 하는 타입인가.
     * 원본은 STRING(1) 과 variant(9) 에만 {@code _encodeXml} 을 태운다.
     */
    public boolean isTextType() {
        return ntype == NTYPE_STRING || ntype == NTYPE_VARIANT;
    }

    // --- 편의 팩토리 (선택 사용) -------------------------------------------------

    public static NexacroColumn string(String id) {
        return new NexacroColumn(id, "STRING", 0);
    }

    public static NexacroColumn string(String id, int size) {
        return new NexacroColumn(id, "STRING", size);
    }

    public static NexacroColumn integer(String id) {
        return new NexacroColumn(id, "INT", 0);
    }

    public static NexacroColumn decimal(String id) {
        return new NexacroColumn(id, "BIGDECIMAL", 0);
    }

    public static NexacroColumn date(String id) {
        return new NexacroColumn(id, "DATE", 0);
    }

    @Override
    public String toString() {
        return "NexacroColumn{" + id + "," + type + "," + size + "}";
    }
}
