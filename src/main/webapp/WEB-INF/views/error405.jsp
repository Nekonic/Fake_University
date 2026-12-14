<%--
  error405.jsp — 405 컨테이너 오류 페이지.

  원본: temp/raw/origin/405.html (1,686B). 원본 WAS(JEUS/WebtoB)가 애플리케이션을 거치지
  않고 직접 내보내는 페이지라서 error.jsp(우리 404 페이지)와는 마크업 계열이 아예 다르다.
  대문자 TABLE 레이아웃 · bgColor 속성 · 주석 처리된 <!--style> 블록까지 원본 그대로다.

  **줄바꿈은 CRLF 다** (원본 응답이 CRLF). LF 로 저장하면 30바이트가 어긋난다.
  파일 맨 끝에 개행이 없는 것도 원본 그대로다 — 마지막 </HTML> 뒤에 아무것도 붙이지 말 것.

  errorDesc(모델 속성) 한 곳만 가변이다. 원본은 Spring MVC 예외 메시지를 그대로 흘려서
  "Request method 'POST' not supported" 가 찍힌다. NwasErrorController 가 같은 문자열을 만든다.
--%><%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" isELIgnored="false" session="false"
%><%!
    /**
     * HTML <b>텍스트 노드</b> 이스케이프.
     *
     * <p>&amp; &lt; &gt; 만 바꾼다. 원본 본문의 작은따옴표(Request method 'POST')는
     * 이스케이프되지 않은 채로 나가므로 여기서도 그대로 둔다 — 속성값이 아니라
     * 엘리먼트 내용이라 따옴표를 바꿀 이유가 없다.
     */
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
                default:   sb.append(c);
            }
        }
        return sb.toString();
    }
%><%
    Object rawDesc = request.getAttribute("errorDesc");
    String desc = (rawDesc == null) ? "" : String.valueOf(rawDesc).trim();
    if (desc.isEmpty()) {
        desc = "Request method '" + String.valueOf(request.getMethod()) + "' not supported";
    }
    pageContext.setAttribute("errorDesc", h(desc));
%><!DOCTYPE HTML PUBLIC "-//IETF//DTD HTML 2.0//EN">
<HTML>
	<HEAD>
		<TITLE>405 Method Not Allowed</TITLE>
<!--style> <H1 {font-family:Courier,Tahoma,Arial,sans-serif;color:white;background-color:#525D76;font-size:22px;} H2 {font-family:Courier,Tahoma,Arial,sans-serif;color:white;background-color:#525D76;font-size:16px;} H3 {font-family:Courier,Tahoma,Arial,sans-serif;color:white;background-color:#525D76;font-size:14px;} BODY {font-family:Courier,Tahoma,Arial,sans-serif;color:black;background-color:white;} B {font-family:Courier,Tahoma,Arial,sans-serif;color:white;background-color:#525D76;} P {font-family:Courier,Tahoma,Arial,sans-serif;background:white;color:black;font-size:12px;}A {color : black;}A.name {color : black;}HR {color : #525D76;}></style-->
	</HEAD>
	<BODY>
		<hr align="center" noShade>
		<br>
		<TABLE cellSpacing="5" cellPadding="5" width="100%" bgColor="#ffffff" border="0">
			<TR>
				<TD bgColor="#b2b2b2">
					<STRONG><FONT size="5"><FONT face="Courier">&nbsp; </FONT><FONT face="Arial">HTTP Status&nbsp;<FONT color="#6600cc">:&nbsp;405 - 405 Method Not Allowed</FONT></FONT></FONT></STRONG>
				</TD>
			</TR>
		</TABLE>
		<br>
		<hr align="center" noShade>
		<br>
		<TABLE cellSpacing="5" cellPadding="5" width="100%" bgColor="#ffffff" border="0">
			<TR>
				<TD vAlign="top" align="right" width="140" bgColor="#e0e0e0">
					<P align="center"><FONT face="Courier" color="#0a246a" size="4"><STRONG>Description</STRONG></FONT></P>
				</TD>
				<TD bgColor="#f0e0e0">
					<DIV align="left"><PRE><FONT face=Courier size=4>${errorDesc}</FONT></PRE></DIV>
				</TD>
			</TR>
		</TABLE>
	</BODY>
</HTML>