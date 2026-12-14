<%--
  login.jsp — 비로그인 상태의 GET /main/index.do, GET /login.do 응답.

  원본: temp/raw/index2.html (4,531B) / temp/raw/login.do.html — 두 파일은
  _RESOURCE_VERSION_ 값 하나만 다르고 나머지는 바이트 동일하다.
  마크업 구조 · 클래스명 · 스크립트 로드 순서를 원본 그대로 유지한다.
  (/common/css/login.css 와 /common/js/login.js 가 이 DOM 을 그대로 전제한다.)

  주의 — 원본 그대로 유지해야 하는 것:
   * <span class="placeholder"> 2종은 IE placeholder 폴리필용. login.js 가 참조하므로 삭제 금지.
   * <input type="hidden" id="confirmFlag"/> 는 name 도 value 도 없다. jQuery .val() 이 "" 를 준다.
     서버는 confirmFlag 를 @RequestParam(required=false, defaultValue="") 로 받아야 한다.
   * <script> 순서 jquery → rsa.js → jsbn.js → prng4.js → rng.js → login.js.
     rsa.js 가 jsbn.js 보다 먼저지만 전부 함수 선언 호이스팅이라 동작한다. 정렬하지 말 것.
   * jQuery 는 반드시 1.8.2. login.js 25행이 $.browser.msie 를 쓰는데 1.9 에서 제거되었다.
   * login.css 가 /common/image/*.png 를 절대경로로 참조한다 → ROOT 컨텍스트(ROOT.war) 배포 필수.

  이 파일은 원본 index2.html 과 줄 단위로 1:1 대응한다.
  **줄바꿈은 CRLF 다** — 원본 응답이 CRLF 이고 JSP 는 템플릿 텍스트의 줄바꿈을 그대로 출력하므로,
  이 파일을 LF 로 저장하면 응답 바이트가 원본과 101바이트 어긋난다. 에디터의 자동 LF 변환 금지.
  들여쓰기·행말 공백까지 원본 그대로이므로 "정리"하지 말 것.

  모델 속성(모두 선택, 없으면 기본값): siteTitle, siteUrl, portalUrl, language,
                                       resourceVersion, returnUrl
--%><%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" isELIgnored="false" session="false"
%><%!
    /** null 이거나 빈 문자열이면 기본값. */
    private static String def(Object v, String d) {
        if (v == null) return d;
        String s = String.valueOf(v);
        return s.isEmpty() ? d : s;
    }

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

    /** JS 문자열 리터럴용 이스케이프. < 를 < 로 바꾸므로 </script> 브레이크아웃도 막힌다. */
    private static String js(Object v) {
        if (v == null) return "";
        String s = String.valueOf(v);
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '\\': sb.append("\\\\");    break;
                case '"':  sb.append("\\\"");    break;
                case '\'': sb.append("\\'");     break;
                case '\r': sb.append("\\r");     break;
                case '\n': sb.append("\\n");     break;
                case '<':  sb.append("\\u003c"); break;
                case '>':  sb.append("\\u003e"); break;
                case '&':  sb.append("\\u0026"); break;
                default:   sb.append(c);
            }
        }
        return sb.toString();
    }
%><%
    String siteTitle = def(request.getAttribute("siteTitle"), "우석대학교 - 통합정보시스템");
    String siteUrl   = def(request.getAttribute("siteUrl"),   "");
    String portalUrl = def(request.getAttribute("portalUrl"), "");

    // 원본 <select id="language"> 의 어휘로 제한. login.js 는 ko 이외를 영문 메시지 분기로만 쓴다.
    String language = def(request.getAttribute("language"), "ko");
    if (!("ko".equals(language) || "en".equals(language) || "jp".equals(language) || "cn".equals(language))) {
        language = "ko";
    }

    // 컨트롤러가 System.currentTimeMillis() 를 넣어준다. 숫자가 아니면 버리고 새로 만든다.
    String resourceVersion = def(request.getAttribute("resourceVersion"), String.valueOf(System.currentTimeMillis()));
    if (!resourceVersion.matches("[0-9]+")) {
        resourceVersion = String.valueOf(System.currentTimeMillis());
    }

    // CTF: 원본 동작 그대로 (검증 없음)
    // returnUrl 은 딥링크로 진입해 로그인 페이지로 튕긴 경우에만 서버가 조건부로 렌더한다
    // (원본 index2.html 의 mainFrm 에는 없다 — login.js 에만 등장하는 필드다).
    // login.js 271행이 $("#mainFrm").attr("action", returnUrl) 로 무검증 주입하므로
    // 여기서는 HTML 이스케이프만 하고 값 자체(스킴/호스트/경로)는 일절 검증하지 않는다.
    String returnUrl = def(request.getAttribute("returnUrl"), "");
    String returnUrlField = returnUrl.isEmpty()
        ? ""
        : "\t\t<input type=\"hidden\" name=\"returnUrl\" value=\"" + h(returnUrl) + "\"/>\r\n";

    // JS 리터럴 / HTML 로 각각 미리 이스케이프해 두고 아래 본문에서는 EL 로만 꺼내 쓴다.
    pageContext.setAttribute("resourceVersion", resourceVersion);
    pageContext.setAttribute("contextPath",     js(request.getContextPath()));  // ROOT.war 배포 시 ""
    pageContext.setAttribute("language",        language);
    pageContext.setAttribute("siteUrlJs",       js(siteUrl));
    pageContext.setAttribute("siteTitleJs",     js(siteTitle));
    pageContext.setAttribute("portalUrlJs",     js(portalUrl));
    pageContext.setAttribute("siteTitleHtml",   h(siteTitle));
%><!DOCTYPE html>
<html>
	<head>
		<title>${siteTitleHtml}</title>
		<meta http-equiv="Content-Script-Type" content="text/javascript">
		<meta http-equiv="Content-Style-Type" content="text/css">
		<meta http-equiv="X-UA-Compatible" content="IE=edge,chrome=1">
		<meta http-equiv="title" content="${siteTitleHtml}">
		<meta http-equiv="description" content="${siteTitleHtml}">
		<meta http-equiv="keywords" content="${siteTitleHtml}">
		<meta name="viewport" content="width=device-width,initial-scale=1.0">
		<meta name="format-detection" content="telephone=no, address=no, email=no">
		<link rel="shortcut icon" href="${pageContext.request.contextPath}/favicon.ico">
		<link href="${pageContext.request.contextPath}/common/css/reset.css" media="all" rel="stylesheet" type="text/css">
		<link href="${pageContext.request.contextPath}/common/css/login.css" media="all" rel="stylesheet" type="text/css">
		<script>
			var _RESOURCE_VERSION_ = "${resourceVersion}";
			var _CONTEXT_PATH_ = "${contextPath}";
			var _LANGUAGE_ = "${language}";
			var _SITE_URL_ = "${siteUrlJs}";
			var _SITE_TITLE_ = "${siteTitleJs}";
			var _PORTAL_URL_ = "${portalUrlJs}";
		</script>
	</head>
	<body>
		<noscript>
			<div class="noscript">
				<p>현재 브라우저가 스크립트를 지원하지 않습니다. 원활한 홈페이지 사용을 위해 스크립트를 허용하거나 최신버전으로 업데이트해주세요.</p>
			</div>
		</noscript>
		<div class="wrap">
			<div class="login_top_back"></div>
			<div class="login_wrap">
				<div class="login_title">
					<img src="${pageContext.request.contextPath}/common/image/login_logo.png" alt="${siteTitleHtml}"/>
				</div>
				<div class="login_box">
					<div class="login_left">
						<img src="${pageContext.request.contextPath}/common/image/login_left.png" alt="${siteTitleHtml}"/>
						<p>나를 알아주는<strong><span>우석대학교</span>입니다.</strong></p>
					</div>
					<div class="login_form">
						<div class="inner">								
							<form id="loginFrm" name="loginFrm" autocomplete="off">
								<input type="hidden" id="confirmFlag"/>
								<div class="login_input_box">
									<div class="login_input">
										<label for="loginId"><span>아이디</span></label>
										<div class="input">
											<input type="text" id="loginId" placeholder="아이디를 입력해주세요."/>
											<span id="loginIdPlaceHolder" class="placeholder">아이디를 입력해주세요.</span>
										</div>
									</div>
									<div class="login_input">
										<label for="loginPwd"><span>비밀번호</span></label>
										<div class="input">
											<input type="password" id="loginPwd" placeholder="비밀번호를 입력해주세요." autocomplete="off"/>
											<span id="loginPwPlaceHolder" class="placeholder">비밀번호를 입력해주세요.</span>
										</div>
										<div id="capslock_msg" class="capslock_msg">
											CapsLock이 켜져 있습니다.</div>
										</div>
									<div class="login_input02">
										<div class="input">
											<div class="login_save">
												<input type="checkbox" id="saveId"/>
												<label for="saveId">아이디 저장</label>
											</div>
											<div class="login_select">
												<select id="language">
													<option value="ko"${language eq 'ko' ? ' selected="selected"' : ''}>한국어</option>
													<option value="en"${language eq 'en' ? ' selected="selected"' : ''}>영어</option>
													<option value="jp"${language eq 'jp' ? ' selected="selected"' : ''}>일본어</option>
													<option value="cn"${language eq 'cn' ? ' selected="selected"' : ''}>중국어</option>
												</select>
											</div>
										</div>
									</div>
								</div>
								<div class="login_button_box">
									<div class="login_button">
										<button type="button" id="loginBtn">로그인</button>
									</div>
								</div>
							</form>							
						</div>
					</div>
				</div>
			</div>
			<div class="login_bottom_back"></div>
		</div>
		<form id="mainFrm" name="mainFrm" method="post" action="${pageContext.request.contextPath}/main/index.do">
		<input type="hidden" name="userDivRcd" value=""/>
<%= returnUrlField %>			</form>
		<script type="text/javascript" src="${pageContext.request.contextPath}/common/js/jquery-1.8.2.min.js"></script>
		<script type="text/javascript" src="${pageContext.request.contextPath}/common/js/rsa.js"></script>
		<script type="text/javascript" src="${pageContext.request.contextPath}/common/js/jsbn.js"></script>
		<script type="text/javascript" src="${pageContext.request.contextPath}/common/js/prng4.js"></script>
		<script type="text/javascript" src="${pageContext.request.contextPath}/common/js/rng.js"></script>
		<script type="text/javascript" src="${pageContext.request.contextPath}/common/js/login.js"></script>
		</body>
</html>