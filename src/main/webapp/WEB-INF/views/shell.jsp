<%--
  shell.jsp — 로그인 후 /main/index.do 가 내려주는 Nexacro N 셸 (원본 297KB, 미수집).

  ANALYSIS.md 3절 부트스트랩 재현. fn_initNexacro(/common/js/nexacro.js, 난독화 해제본 기준) 동작:
     1) FV_UI_PATH = cfg.uiPath
     2) cfg.operEnv != "local" 이면 fn_setMultiPreventTimer()   ← 다중창 차단(클라이언트 전용)
     3) fn_setNxCustom()   nexacro._getProjectBaseURL 을 origin + FV_UI_PATH + "/" 로 덮어씀
     4) screeninfo 각 항목 httptimeout 이 없으면 "600"
     5) nexacro._initHTMLSysEvent(window, document)    ← body 가 있어야 하므로 body onload 로 기동
     6) nexacro._initEnvironment(screeninfo)
     7) nexacro._prepareManagerFrame(onloadframework)  → onloadframework() → nexacro._loadADL()
     8) initialData 각 키를 nexacro.setInitialVariable("application", key, value)

  ADL(AppMainFrame.xadl.js) application_onload 가 읽는 값:
    gv_operEnv   "production" 이면 Eco.Logger.logLevel=1 + ComService 오류 메시지 마스킹
                 "local" 이면 다중창 차단이 꺼진다 → CTF 대상 유지를 위해 local 은 피할 것
                 "development" 권장: NetFunnel 자동 우회(comWoosuk.gfn_netfunnel), 차단은 유지
    gv_reportUrl services["reporturl"].url 로 그대로 대입된다 (xadl 미선언, initialData 전용)
    gv_appUrl    Lib/comReport.xjs.js 가 사용                  (xadl 미선언, initialData 전용)
  이어서 Iject.appOnload(app) 가 svcurl 을 origin + "/" 로 재설정하므로
  모든 .do 호출이 루트 절대경로가 된다 → ROOT.war 로 배포해야 한다.

  주의:
   * CSS/JS 는 전부 ?ver=<resourceVersion> 을 달고 나간다. 정적 서빙 측은 쿼리스트링을 무시해야 한다.
   * jQuery 코어를 반드시 함께 실어야 한다. IjectJS.Mdi(좌측메뉴 애니메이션·리사이저)와
     ComService.getSessionTimer($.ajax) 가 $ 를 요구하고, jquery-ui 도 코어가 선행이다.
   * <div id="nexacontainer"> 는 원본 마크업 유지용이다. 실제 컨테이너는 런타임이 body 밑에
     따로 만든다(CompBase.js WindowElement). nexacro.css 의 body#mainframe 선택자도 런타임이
     body.id 를 "mainframe" 으로 바꿔 놓기 때문에 성립한다.

  모델 속성(모두 선택, 없으면 기본값): operEnv, uiPath, siteTitle, language, appUrl, reportUrl,
      hasUserSession, userDivRcd, checkSugangNetfunnel, initMenuSeq, initParam, resourceVersion
--%><%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" isELIgnored="false" session="false"
%><%!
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

    /**
     * JS 문자열 리터럴용 이스케이프.
     * gv_initMenuSeq / gv_initParam 은 딥링크 쿼리스트링에서 그대로 흘러오므로 필수다.
     * < 를 < 로 바꾸므로 </script> 브레이크아웃도 함께 막힌다.
     */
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

    // "local" 은 다중창 차단(CTF 대상)까지 꺼버리므로 기본값에서 제외한다.
    String operEnv = def(request.getAttribute("operEnv"), "development");

    String uiPath = def(request.getAttribute("uiPath"), "/ui");

    String language = def(request.getAttribute("language"), "ko");
    if (!language.matches("[a-zA-Z]{2}")) {
        language = "ko";
    }

    int port = request.getServerPort();
    String origin = request.getScheme() + "://" + request.getServerName()
                  + ((port == 80 || port == 443) ? "" : ":" + port);
    String appUrl    = def(request.getAttribute("appUrl"),    origin);
    String reportUrl = def(request.getAttribute("reportUrl"), origin);

    // 이 뷰는 로그인 상태에서만 렌더된다. "true" 여야 Login.xfdl 이 폼을 감추고
    // fn_sessionLogin() → main/sessionLogin.do → fn_main() → main/selectMain.do 로 곧장 진행한다.
    String hasUserSession = def(request.getAttribute("hasUserSession"), "true");

    // CTF: 원본 동작 그대로 (검증 없음)
    // userDivRcd 는 로그인 페이지의 hidden 필드로 POST 되어 그대로 셸까지 흘러온다.
    // MainFrame.fn_set 의 포틀릿 선택, TopFrame 의 관리자 버튼 노출, MDIFrame 탭 우클릭 메뉴가
    // 전부 클라이언트가 들고 있는 이 값만 보고 판단한다. 서버측 재검증을 넣지 않는 것이 원본이다.
    String userDivRcd = def(request.getAttribute("userDivRcd"), "CC00501");   // CC00501 = 학생

    String checkSugangNetfunnel = "true".equals(String.valueOf(request.getAttribute("checkSugangNetfunnel")))
                                  ? "true" : "false";

    // 딥링크. gv_initMenuSeq → TopFrame.fn_set 말미의 fn_initLeftMenu,
    //         gv_initParam   → comForm.gfn_getInitParam ("^" 구분)
    String initMenuSeq = def(request.getAttribute("initMenuSeq"), "");
    String initParam   = def(request.getAttribute("initParam"),   "");

    String resourceVersion = def(request.getAttribute("resourceVersion"), String.valueOf(System.currentTimeMillis()));
    if (!resourceVersion.matches("[0-9]+")) {
        resourceVersion = String.valueOf(System.currentTimeMillis());
    }

    pageContext.setAttribute("resourceVersion", resourceVersion);
    pageContext.setAttribute("siteTitleHtml",   h(siteTitle));

    // JS 리터럴로 미리 이스케이프해 두고 아래 인라인 스크립트에서는 EL 로만 꺼내 쓴다.
    pageContext.setAttribute("gvOperEnv",              js(operEnv));
    pageContext.setAttribute("gvUiPath",               js(uiPath));
    pageContext.setAttribute("gvSiteTitle",            js(siteTitle));
    pageContext.setAttribute("gvLanguage",             js(language));
    pageContext.setAttribute("gvAppUrl",               js(appUrl));
    pageContext.setAttribute("gvReportUrl",            js(reportUrl));
    pageContext.setAttribute("gvHasUserSession",       js(hasUserSession));
    pageContext.setAttribute("gvUserDivRcd",           js(userDivRcd));
    pageContext.setAttribute("gvCheckSugangNetfunnel", js(checkSugangNetfunnel));
    pageContext.setAttribute("gvInitMenuSeq",          js(initMenuSeq));
    pageContext.setAttribute("gvInitParam",            js(initParam));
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
		<link rel="stylesheet" type="text/css" href="${pageContext.request.contextPath}/common/css/nexacro.css?ver=${resourceVersion}">
		<link rel="stylesheet" type="text/css" href="${pageContext.request.contextPath}/ui/_resource_/_theme_/appTeal/theme_chrome.css?ver=${resourceVersion}">
		<link rel="stylesheet" type="text/css" href="${pageContext.request.contextPath}/ui/_resource_/_theme_/appTeal/xcssrc_grid_cell_style_chrome.css?ver=${resourceVersion}">
		<script type="text/javascript" src="${pageContext.request.contextPath}/ui/nexacrolib/framework/Framework.js?ver=${resourceVersion}"></script>
		<script type="text/javascript" src="${pageContext.request.contextPath}/ui/nexacrolib/component/CompBase.js?ver=${resourceVersion}"></script>
		<script type="text/javascript" src="${pageContext.request.contextPath}/ui/nexacrolib/component/ComComp.js?ver=${resourceVersion}"></script>
		<script type="text/javascript" src="${pageContext.request.contextPath}/ui/nexacrolib/component/Grid.js?ver=${resourceVersion}"></script>
		<script type="text/javascript" src="${pageContext.request.contextPath}/ui/nexacrolib/component/DeviceAPI.js?ver=${resourceVersion}"></script>
		<script type="text/javascript" src="${pageContext.request.contextPath}/ui/nexacrolib/component/ListView.js?ver=${resourceVersion}"></script>
		<script type="text/javascript" src="${pageContext.request.contextPath}/ui/nexacrolib/component/EcoLibrary.js?ver=${resourceVersion}"></script>
		<script type="text/javascript" src="${pageContext.request.contextPath}/ui/nexacrolib/component/IjectJS.js?ver=${resourceVersion}"></script>
		<script type="text/javascript" src="${pageContext.request.contextPath}/ui/nexacrolib/component/ComService.js?ver=${resourceVersion}"></script>
		<script type="text/javascript" src="${pageContext.request.contextPath}/ui/nexacrolib/component/ExtComp.js?ver=${resourceVersion}"></script>
		<script type="text/javascript" src="${pageContext.request.contextPath}/ui/nexacrolib/component/RdReport.js?ver=${resourceVersion}"></script>
		<script type="text/javascript" src="${pageContext.request.contextPath}/ui/nexacrolib/component/Previewer.js?ver=${resourceVersion}"></script>
		<script type="text/javascript" src="${pageContext.request.contextPath}/ui/nexacrolib/component/Wysiwyg.js?ver=${resourceVersion}"></script>
		<script type="text/javascript" src="${pageContext.request.contextPath}/ui/nexacrolib/component/Chart.js?ver=${resourceVersion}"></script>
		<script type="text/javascript" src="${pageContext.request.contextPath}/ui/nexacrolib/component/NxPivot.js?ver=${resourceVersion}"></script>
		<script type="text/javascript" src="${pageContext.request.contextPath}/ui/environment.xml.js?ver=${resourceVersion}"></script>
		<script type="text/javascript" src="${pageContext.request.contextPath}/common/js/nexacro.js?ver=${resourceVersion}"></script>
		<script type="text/javascript" src="${pageContext.request.contextPath}/common/js/jquery-1.8.2.min.js?ver=${resourceVersion}"></script>
		<script type="text/javascript" src="${pageContext.request.contextPath}/common/js/jquery-ui-1.10.2.min.js?ver=${resourceVersion}"></script>
		<script type="text/javascript" src="${pageContext.request.contextPath}/netfunnel/netfunnel.js?ver=${resourceVersion}"></script>
		<script type="text/javascript">
			function oninitframework(screeninfo, initialData) {
				fn_initNexacro({
					operEnv     : "${gvOperEnv}",
					uiPath      : "${gvUiPath}",
					screeninfo  : screeninfo,
					initialData : initialData
				});
			}

			function initFrame() {
				var screeninfo = [
					{"id":"screen_generated_basemdi",       "type":"desktop",       "xadl":"AppMainFrame.xadl.js", "width":"", "height":"", "specifiedos":"", "specifiedlocale":"", "zoomfactortype":"", "userzoom":"", "httptimeout":"600"},
					{"id":"screen_generated_MobMainFrame",  "type":"mobile_small",  "xadl":"MobMainFrame.xadl.js", "width":"", "height":"", "specifiedos":"", "specifiedlocale":"", "zoomfactortype":"", "userzoom":"", "httptimeout":"600"},
					{"id":"screen_generated_MobMainFrame2", "type":"mobile_medium", "xadl":"MobMainFrame.xadl.js", "width":"", "height":"", "specifiedos":"", "specifiedlocale":"", "zoomfactortype":"", "userzoom":"", "httptimeout":"600"},
					{"id":"screen_generated_MobMainFrame3", "type":"mobile_large",  "xadl":"MobMainFrame.xadl.js", "width":"", "height":"", "specifiedos":"", "specifiedlocale":"", "zoomfactortype":"", "userzoom":"", "httptimeout":"600"}
				];

				var initialData = {};
				initialData["gv_hasUserSession"]       = "${gvHasUserSession}";
				initialData["gv_userDivRcd"]           = "${gvUserDivRcd}";
				initialData["gv_operEnv"]              = "${gvOperEnv}";
				initialData["gv_siteTitle"]            = "${gvSiteTitle}";
				initialData["gv_language"]             = "${gvLanguage}";
				initialData["gv_appUrl"]               = "${gvAppUrl}";
				initialData["gv_reportUrl"]            = "${gvReportUrl}";
				initialData["gv_checkSugangNetfunnel"] = "${gvCheckSugangNetfunnel}";
				initialData["gv_initMenuSeq"]          = "${gvInitMenuSeq}";
				initialData["gv_initParam"]            = "${gvInitParam}";

				oninitframework(screeninfo, initialData);
			}
		</script>
	</head>
	<body onload="initFrame()">
		<div id="nexacontainer" class="nexasimplecontainer"></div>
	</body>
</html>