<%--
  error.jsp — 404 / 405 / 500 공용 오류 페이지.

  원본: temp/raw/origin/404.html (954B). 마크업·클래스명(/common/css/error.css)을 그대로 옮기고
  상태코드와 문구만 밖으로 뺐다. 404 로 렌더하면 원본과 바이트 단위로 동일하다.

  **본문 첫 바이트가 개행(0x0A)이다.** 원본 954B 중 1B 가 <!DOCTYPE 앞의 개행이다.
  마지막 스크립틀릿의 %> 와 <!DOCTYPE html> 사이의 줄바꿈이 바로 그 1바이트이므로
  붙여 쓰지 말 것(붙이면 953B 가 되어 원본과 어긋난다).
  반대로 파일 맨 끝에는 개행이 없다 — </html> 뒤에 아무것도 붙이지 말 것.
  줄바꿈은 LF 다(원본 404.html 에는 CR 이 없다). login.jsp 와 달리 CRLF 로 바꾸지 말 것.

  405 는 여기로 오지 않는다 — 원본이 WAS 컨테이너 페이지를 내므로 error405.jsp 가 맡는다.

  상태코드 결정 순서:
    1) 모델 속성 "status"
    2) javax.servlet.error.status_code   (컨테이너 오류 디스패치가 넣어준다)
    3) response.getStatus()
  문구는 모델 속성 message(=txt1) / detail(=txt2) 로 덮어쓸 수 있고, 없으면 상태코드별 기본값.
  모델에서 온 문구만 HTML 이스케이프한다. 기본 문구는 <br> 을 포함한 이 파일의 리터럴이다.

  주의: 원본 404.html 은 <meta charset> 이 없다. Content-Type 헤더의 charset=UTF-8 로 충분하므로
        원본 그대로 두었다.
--%><%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" isELIgnored="false" session="false"
%><%!
    /** HTML 텍스트/속성값 이스케이프. */
    private static String h(Object v) {
        if (v == null) return "";
        String s = String.valueOf(v);
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&':  sb.append("&amp;");  break;
                case '<':  sb.append("&lt;");   break;
                case '>':  sb.append("&gt;");   break;
                case '"':  sb.append("&quot;"); break;
                case '\'': sb.append("&#39;");  break;
                default:   sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String trimToNull(Object v) {
        if (v == null) return null;
        String s = String.valueOf(v).trim();
        return s.isEmpty() ? null : s;
    }
%><%
    int status = 0;
    Object rawStatus = request.getAttribute("status");
    if (rawStatus == null) {
        rawStatus = request.getAttribute("javax.servlet.error.status_code");
    }
    if (rawStatus instanceof Number) {
        status = ((Number) rawStatus).intValue();
    } else if (rawStatus != null) {
        try {
            status = Integer.parseInt(String.valueOf(rawStatus).trim());
        } catch (NumberFormatException ignore) {
            status = 0;
        }
    }
    if (status <= 0) {
        status = response.getStatus();
    }
    if (status < 100 || status > 599) {
        status = 500;
    }

    String defaultTxt1;
    String defaultTxt2;
    switch (status) {
        case 404:
            // 원본 404.html 의 문구 그대로.
            defaultTxt1 = "요청하신 페이지를 찾을 수 없습니다.";
            defaultTxt2 = "페이지 주소가 정확하지 않거나, 요청하신 페이지의 주소가 변경, 삭제되어 찾을 수 없습니다.<br>이 오류가 계속 발생 할 경우 관리자에게 문의하십시오.";
            break;
        case 405:
            // 정상 경로에서는 여기 오지 않는다(error405.jsp 가 컨테이너 페이지를 낸다).
            // error405 뷰 해석이 실패했을 때만 쓰이는 방어용 기본값이다.
            defaultTxt1 = "허용되지 않은 요청 방식입니다.";
            defaultTxt2 = "요청하신 페이지가 지원하지 않는 방식(Method)으로 호출되었습니다.<br>이 오류가 계속 발생 할 경우 관리자에게 문의하십시오.";
            break;
        case 403:
            defaultTxt1 = "접근 권한이 없습니다.";
            defaultTxt2 = "요청하신 페이지에 접근할 수 있는 권한이 없습니다.<br>이 오류가 계속 발생 할 경우 관리자에게 문의하십시오.";
            break;
        case 500:
            defaultTxt1 = "서버 오류가 발생하였습니다.";
            defaultTxt2 = "요청을 처리하는 중 오류가 발생하였습니다.<br>이 오류가 계속 발생 할 경우 관리자에게 문의하십시오.";
            break;
        default:
            defaultTxt1 = "요청을 처리할 수 없습니다.";
            defaultTxt2 = "요청을 처리하는 중 오류가 발생하였습니다.<br>이 오류가 계속 발생 할 경우 관리자에게 문의하십시오.";
    }

    String message = trimToNull(request.getAttribute("message"));
    String detail  = trimToNull(request.getAttribute("detail"));

    pageContext.setAttribute("errorTitle", "ERROR " + status);
    pageContext.setAttribute("errorTxt1", message != null ? h(message) : defaultTxt1);
    pageContext.setAttribute("errorTxt2", detail  != null ? h(detail)  : defaultTxt2);
%>
<!DOCTYPE html>
<html>
<head>
	<title>${errorTitle}</title>
	<link href="${pageContext.request.contextPath}/common/css/reset.css" media="all" rel="stylesheet" type="text/css">
	<link href="${pageContext.request.contextPath}/common/css/error.css" media="all" rel="stylesheet" type="text/css">
</head>
<body>
	<div class="error_page">
		<div class="error_wrap">
			<div class="error_box">
				<div class="error_tit">
					<p>${errorTitle}</p>
				</div>
				<div class="error_cont">
					<p class="txt1">${errorTxt1}</p>
					<p class="txt2">${errorTxt2}</p>
				</div>
				<div class="error_btn">
					<a class="btn1" href="javascript:location.replace('/');">메인으로</a>
					<a class="btn2" href="javascript:history.go(-1);">뒤로가기</a>
				</div>
			</div>
		</div>
	</div>
</body>
</html>