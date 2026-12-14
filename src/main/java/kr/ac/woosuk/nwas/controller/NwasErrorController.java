package kr.ac.woosuk.nwas.controller;

import javax.servlet.RequestDispatcher;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.web.servlet.error.ErrorController;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.ModelAndView;

import kr.ac.woosuk.nwas.nexacro.NexacroResponse;
import kr.ac.woosuk.nwas.nexacro.NexacroXmlWriter;

/**
 * 404 / 405 / 500 공용 오류 처리.
 *
 * <p>이 빈이 있으면 Spring Boot 의 {@code BasicErrorController} 가 등록되지 않는다
 * ({@code @ConditionalOnMissingBean(ErrorController.class)}). 화이트라벨 페이지도 꺼져 있다.
 *
 * <p>두 갈래로 응답한다.
 * <ul>
 *   <li><b>Nexacro 트랜잭션</b>({@code Content-Type: text/xml} 이거나
 *       {@code X-Requested-With: XMLHttpRequest}) → Dataset XML 로 ErrorCode 를 돌려준다.
 *       프레임워크가 HTTP 상태코드가 아니라 {@code <Parameter id="ErrorCode">} 만 보기 때문이다.
 *       404 → {@code -9404}("해당 요청을 찾을 수 없습니다"), 그 외 → {@code -9998}.</li>
 *   <li><b>405</b> → {@code error405.jsp}. 원본에서 405 만은 애플리케이션 오류 페이지가 아니라
 *       WAS 가 직접 내보내는 컨테이너 페이지라서 마크업 계열이 아예 다르다
 *       (대문자 TABLE 레이아웃 / "Request method 'POST' not supported").</li>
 *   <li><b>브라우저 네비게이션</b> → {@code error.jsp} (원본 404.html 마크업).</li>
 * </ul>
 *
 * <p>스택트레이스·예외 클래스명·요청 파라미터는 어떤 경로로도 노출하지 않는다.
 * 서버 내부 정보는 로그에만 남긴다.
 */
@Controller
public class NwasErrorController implements ErrorController {

    private static final Logger log = LoggerFactory.getLogger(NwasErrorController.class);

    @RequestMapping("/error")
    public ModelAndView handleError(HttpServletRequest request, HttpServletResponse response) {
        int status = resolveStatus(request, response);
        String uri = str(request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI));

        Object ex = request.getAttribute(RequestDispatcher.ERROR_EXCEPTION);
        if (status >= 500 && ex instanceof Throwable) {
            // 원인은 서버 로그에만. 응답 본문에는 어떤 내부 정보도 싣지 않는다.
            log.error("서버 오류 [{}] {}", status, uri, (Throwable) ex);
        } else {
            log.debug("오류 응답 [{}] {}", status, uri);
        }

        response.setStatus(status);

        if (isNexacroTransaction(request)) {
            writeNexacroError(response, status);
            return null;   // 본문을 직접 썼으므로 뷰 해석을 건너뛴다.
        }

        if (status == 405) {
            // 원본은 405 만 WAS 컨테이너 페이지로 답한다(error.jsp 계열이 아니다).
            ModelAndView mav = new ModelAndView("error405");
            mav.setStatus(org.springframework.http.HttpStatus.METHOD_NOT_ALLOWED);
            mav.addObject("errorDesc",
                    "Request method '" + requestMethod(request) + "' not supported");
            return mav;
        }

        ModelAndView mav = new ModelAndView("error");
        mav.setStatus(org.springframework.http.HttpStatus.valueOf(status));
        mav.addObject("status", status);
        return mav;
    }

    // ------------------------------------------------------------------

    /**
     * Nexacro 런타임이 보낸 데이터 트랜잭션인지 판정한다.
     *
     * <p>{@code __startCommunication} 오버라이드(/common/js/nexacro.js 해제본)가 거는 헤더:
     * {@code X-Requested-With: XMLHttpRequest}, {@code Accept: application/xml, text/xml, ...},
     * {@code Content-Type: text/xml}. 원본 오류 디스패치에서는 요청 헤더가 그대로 보존된다.
     */
    private static boolean isNexacroTransaction(HttpServletRequest request) {
        String contentType = request.getContentType();
        if (contentType != null && contentType.toLowerCase(java.util.Locale.ROOT).contains("xml")) {
            return true;
        }
        String xhr = request.getHeader("X-Requested-With");
        if (xhr == null || !"XMLHttpRequest".equalsIgnoreCase(xhr.trim())) {
            return false;
        }
        // getSessionTimer.do 는 jQuery $.ajax 라 XHR 헤더는 붙지만 JSON 을 기대한다.
        // XML 을 명시적으로 받겠다고 한 요청만 Dataset XML 로 답한다.
        String accept = request.getHeader("Accept");
        return accept != null && accept.toLowerCase(java.util.Locale.ROOT).contains("xml");
    }

    private static void writeNexacroError(HttpServletResponse response, int status) {
        NexacroResponse res;
        if (status == 404) {
            res = NexacroResponse.error(NexacroResponse.ERROR_NOT_FOUND, "해당 요청을 찾을 수 없습니다.");
        } else if (status == 405) {
            res = NexacroResponse.error(NexacroResponse.ERROR_GENERAL, "허용되지 않은 요청 방식입니다.");
        } else if (status == 401 || status == 403) {
            // 클라이언트는 -9999 를 받으면 main/logout.do 후 /logout.do 로 이동한다.
            res = NexacroResponse.sessionExpired(null);
        } else {
            res = NexacroResponse.error(NexacroResponse.ERROR_GENERAL, "오류가 발생하였습니다.");
        }

        String xml = NexacroXmlWriter.write(res);
        byte[] bytes = xml.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        // Nexacro 파서는 HTTP 상태코드가 아니라 ErrorCode 만 본다. 상태코드는 그대로 두고 본문만 맞춘다.
        response.setContentType("text/xml;charset=UTF-8");
        response.setCharacterEncoding("UTF-8");
        response.setContentLength(bytes.length);
        try {
            response.getOutputStream().write(bytes);
            response.getOutputStream().flush();
        } catch (java.io.IOException e) {
            log.debug("오류 응답 기록 실패: {}", e.getMessage());
        }
    }

    private static int resolveStatus(HttpServletRequest request, HttpServletResponse response) {
        Object raw = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        int status = 0;
        if (raw instanceof Integer) {
            status = (Integer) raw;
        } else if (raw != null) {
            try {
                status = Integer.parseInt(String.valueOf(raw).trim());
            } catch (NumberFormatException ignore) {
                status = 0;
            }
        }
        if (status <= 0) {
            status = response.getStatus();
        }
        if (status < 400 || status > 599) {
            status = 500;
        }
        return status;
    }

    private static String str(Object v) {
        return v == null ? "" : String.valueOf(v);
    }

    /**
     * 405 본문에 찍을 요청 메서드.
     *
     * <p>{@code javax.servlet.error.message}(Spring 의 예외 메시지)를 그대로 쓰지 않는다.
     * Spring 버전에 따라 문구가 달라지고("not supported" ↔ "is not supported"),
     * 그 값이 응답 본문에 그대로 실리기 때문이다. 원본 문구는 고정이므로 여기서 직접 만든다.
     *
     * <p>오류 디스패치에서도 {@code getMethod()} 는 원래 메서드를 그대로 돌려준다.
     * 컨테이너가 걸러주지만 만약을 대비해 HTTP 토큰 문자만 통과시킨다.
     */
    private static String requestMethod(HttpServletRequest request) {
        String m = request.getMethod();
        if (m == null || m.isEmpty() || m.length() > 20 || !m.matches("[A-Za-z-]+")) {
            return "UNKNOWN";
        }
        return m.toUpperCase(java.util.Locale.ROOT);
    }
}
