<%--
  notAllowMultiWindow.jsp — GET /main/notAllowMultiWindow.do

  원본 응답(806B)을 바이트 단위로 복원한 것이다. 원본은 error.css 를 쓰는
  404 페이지(temp/raw/origin/404.html)와 완전히 같은 껍데기이고, 문구 3곳만 다르다:
  <title> 는 사이트 제목 그대로, error_tit 는 "중복 창이 감지되었습니다.",
  txt1 은 "통합정보시스템은 1개의 브라우저 탭에서만 허용됩니다." 이고 <b>txt2 는 없다</b>.
  버튼 2개(메인으로 / 뒤로가기)는 404 페이지와 글자·href 까지 동일하다.

  바이트를 흔드는 것들 — 손대지 말 것:
   * meta / favicon link 가 없다. 404 페이지에도 없다.
   * 404 페이지와 달리 <!DOCTYPE 앞에 개행이 없다. 마지막 %> 뒤에 줄을 띄우지 말 것.
   * 파일 끝에도 개행이 없다.
   * 줄바꿈은 LF 다(원본에 CR 이 없다). login.jsp 와 달리 CRLF 로 바꾸지 말 것.

  CTF: 원본 동작 그대로 (검증 없음)
  판정은 100% 클라이언트에서 이뤄진다. /common/js/nexacro.js (난독화 해제본):
      FV_CURRENT_FRAME_VAL        = Number(new Date().getTime())   // 스크립트 로드 시각 = 탭 ID
      FV_MULTI_PREVENT_COOKIE_KEY = "FV_MULTI_PREVENT_COOKIE_KEY"  // 쿠키 이름이 변수명과 같다
      FV_USE_MULTI_PREVENT        = true
  fn_setMultiPreventTimer() 가 쿠키를 자기 타임스탬프로 덮어쓴 뒤 setInterval 1000ms 로
  다시 읽어, 값이 자기 것과 다르면 alert("중복창이 감지되었습니다") 후 이 URL 로 이동한다.
  → 나중에 연 탭이 쿠키를 덮어쓰므로 튕겨나가는 쪽은 항상 "먼저 열려 있던 탭"이다.

  서버는 이 페이지만 서빙하고 쿠키를 읽지도 쓰지도 검증하지도 않는다 — 그게 원본 동작이다.
  우회 경로(전부 클라이언트측): 쿠키 삭제/고정, FV_USE_MULTI_PREVENT=false,
  clearInterval(FV_MULTI_PREVENT_TIMER), operEnv="local" 주입, JS 비활성.

  이 페이지에는 nexacro.js 를 절대 싣지 않는다. 실으면 이 탭까지 쿠키 경쟁에 끼어든다.
--%><%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" isELIgnored="false" session="false"
%><!DOCTYPE html>
<html>
<head>
	<title>우석대학교 - 통합정보시스템</title>
	<link href="${pageContext.request.contextPath}/common/css/reset.css" media="all" rel="stylesheet" type="text/css">
	<link href="${pageContext.request.contextPath}/common/css/error.css" media="all" rel="stylesheet" type="text/css">
</head>
<body>
	<div class="error_page">
		<div class="error_wrap">
			<div class="error_box">
				<div class="error_tit">
					<p>중복 창이 감지되었습니다.</p>
				</div>
				<div class="error_cont">
					<p class="txt1">통합정보시스템은 1개의 브라우저 탭에서만 허용됩니다.</p>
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