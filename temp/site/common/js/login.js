var _login_ = false;
var _save_cookie_id_ = "SAVE_ID_KEY";
var _ie_cookie_id_ = "IE_ERROR_INFO";
var _is_ie_ = false;

$(function(){	
	//아이디 저장 여부 쿠키 체크
	var cookieVal = fn_getCookie(_save_cookie_id_);
	if(cookieVal != null && $.trim(cookieVal) !== "") {
		$("#saveId").prop("checked", true);
		$("#loginId").val(cookieVal);
		$("#loginPwd").focus();
	} else {
		$("#loginId").focus();	
	}
	
	_is_ie_ = false;
	var isIeAndLowerThan11 = false;
	
	try {
		var agent = navigator.userAgent.toLowerCase();
		if ((navigator.appName == 'Netscape' && navigator.userAgent.search('Trident') != -1) || (agent.indexOf("msie") != -1) ) {
			_is_ie_ = true;
		}
		if ($.browser.msie && $.browser.version <= 10) {
			isIeAndLowerThan11 = true;
		}
	} catch(e) {
		
	}
	
	if(_is_ie_ === true) {
		$(".login_input > .input > input").attr("placeholder", "");
		$(".login_input > .input > .placeholder").addClass("active");
	}
	
	if(fn_isCookieEnabled() === false) {
		$("body").before($('<div class="disabledCookie"><p>쿠키를 사용할 수 없습니다. 브라우저 설정을 확인해주세요.</p></div>'));
	} else if (_is_ie_ === true) {
		var ieCookieVal = fn_getCookie(_ie_cookie_id_);
		if(!(ieCookieVal != null && $.trim(ieCookieVal) !== "")) {
			$("body").before($('<div id="ie_error" class="ie_error"><p>Internet Explorer(IE)에 대한  지원이 종료됩니다. 최적화된 서비스 이용을 위해 Edge 혹은 다른 브라우저를 이용해주세요.<a href="javascript:fn_removeIeInfo();">일주일동안 보지 않기</a></p></div>'));
		} else if (isIeAndLowerThan11) {
			$("body").before($('<div id="ie_error" class="ie_error"><p>인터넷 익스플로러 11 버전 이상에서 정상 이용하실 수 있습니다. 다운로드후 사용하시겠습니까?<a href="https://support.microsoft.com/ko-kr/help/17621/internet-explorer-downloads">다운로드</a></p></div>'));
		}
	}
})

$(document).on("keydown", "#loginId", function(e){
	var loginId = $("#loginId").val();
	if(_is_ie_ === true) {
		if(loginId != null && $.trim(loginId) != "" && typeof loginId != "undefined") {
			$("#loginIdPlaceHolder").removeClass("active");
		} else {
			$("#loginIdPlaceHolder").addClass("active");
		}
	}
	if(e.which == 13) {
		if(loginId != null && $.trim(loginId) != "" && typeof loginId != "undefined") {
			var loginPwd = $("#loginPwd").val();
			if(loginPwd == null || $.trim(loginPwd) == "" || typeof loginPwd == "undefined") {
				$("#loginPwd").focus();
			} else {
				fn_doLogin();
			}
		}
	}
})

$(document).on("keyup", "#loginId", function(e){
	if(_is_ie_ === true) {
		var loginId = $("#loginId").val();
		if(loginId != null && $.trim(loginId) != "" && typeof loginId != "undefined") {
			$("#loginIdPlaceHolder").removeClass("active");
		} else {
			$("#loginIdPlaceHolder").addClass("active");
		}
	}
})

$(document).on("focus", "#loginId", function(e){
	if(_is_ie_ === true) {
		var loginId = $("#loginId").val();
		if(loginId == null || $.trim(loginId) == "" || typeof loginId == "undefined") {
			$("#loginIdPlaceHolder").addClass("active");
		} else {
			$("#loginIdPlaceHolder").removeClass("active");
		}
	}
})

$(document).on("keydown", "#loginPwd", function(e){
	var loginPwd = $("#loginPwd").val();
	if(_is_ie_ === true) {
		if(loginPwd != null && $.trim(loginPwd) != "" && typeof loginPwd != "undefined") {
			$("#loginPwPlaceHolder").removeClass("active");
		} else {
			$("#loginPwPlaceHolder").addClass("active");
		}
	}
})

$(document).on("keyup", "#loginPwd", function(e){
	if(_is_ie_ === true) {
		var loginPwd = $("#loginPwd").val();
		if(loginPwd != null && $.trim(loginPwd) != "" && typeof loginPwd != "undefined") {
			$("#loginPwPlaceHolder").removeClass("active");
		} else {
			$("#loginPwPlaceHolder").addClass("active");
		}
	}
})


$(document).on("keypress", "#loginPwd", function(e){
	fn_checkCapslock(e);
});

$(document).on("focus", "#loginPwd", function(e){
	if(_is_ie_ === true) {
		var loginPwd = $("#loginPwd").val();
		if(loginPwd == null || $.trim(loginPwd) == "" || typeof loginPwd == "undefined") {
			$("#loginPwPlaceHolder").addClass("active");
		} else {
			$("#loginPwPlaceHolder").removeClass("active");
		}
	}
})

$(document).on("blur", "#loginPwd", function(e){
	fn_hideCapsLock();
});

function fn_checkCapslock(e)  {
	var keyCode = 0;
    var shiftKey = false;
    keyCode = e.keyCode;
    shiftKey = e.shiftKey;
    if (((keyCode >= 65 && keyCode <= 90) && !shiftKey) || ((keyCode >= 97 && keyCode <= 122) && shiftKey)) {
		fn_showCapsLock();
    } else {
        fn_hideCapsLock();
    }
}

function fn_showCapsLock() {
	$("#capslock_msg").addClass("show");
}

function fn_hideCapsLock() {
	$("#capslock_msg").removeClass("show");
}

$(document).on("keydown", "#loginPwd", function(e){
	if(e.which == 13) {
		var loginPwd = $("#loginPwd").val();
		if(loginPwd != null && $.trim(loginPwd) != "" && typeof loginPwd != "undefined") {
			fn_doLogin();
		}		
	}
})

$(document).on("click", "#loginBtn", function(){
	fn_doLogin();
})

//로그인
function fn_doLogin() {
	//모바일 여부 체크
	/*
	if(fn_isMobile()) {
		alert("모바일에선 통합정보시스템을 이용하실 수 없습니다.");
		return;
	}
	*/
	if(fn_isCookieEnabled() === false) {
		alert("쿠키를 사용할 수 없습니다. 브라우저 설정을 확인해주세요.");
		return;
	}
	
	if(!_login_) {
	
		fn_openLoading();
		
		var loginId = $("#loginId").val();
		var loginPwd = $("#loginPwd").val();
		var confirmFlag = $("#confirmFlag").val();
		var language = $("#language").val();
		
		if(loginId == null || $.trim(loginId) == "" || typeof loginId == "undefined") {
			var msg = "아이디를 입력해주세요.";
			if(language != "ko") {
				msg = "Please enter your ID.";
			}
			alert(msg);
			$("#loginId").focus();
			fn_closeLoading();
			return;
		}
		
		if(loginPwd == null || $.trim(loginPwd) == "" || typeof loginPwd == "undefined") {
			var msg = "비밀번호를 입력해주세요.";
			if(language != "ko") {
				msg = "Please enter your password.";
			}
			alert(msg);
			$("#loginPwd").focus();
			fn_closeLoading();
			return;
		}
		
		$.ajax({
			type : "GET",
			url : _CONTEXT_PATH_ + "/getRsa.do",
			success : function(res) {		
				var errorCode = res.errorCode;
				var errorMsg = res.errorMsg;
				if(errorCode !== "0") {
					alert(errorMsg);
				} else {
					try {
						var rsaModulus = res.rsaModulus;
						var rsaExponent = res.rsaExponent;
						var rsa = new RSAKey();
						rsa.setPublic(rsaModulus, rsaExponent);
						loginPwd = rsa.encrypt(loginPwd);
					} catch(e) {
						console.log(e);
						errorMsg = "비밀번호 암호화중 오류가 발생하였습니다."
						if(language != "ko") {
							errorMsg = "An error occurred during password encryption.";
						}
						alert(errorMsg);
						fn_closeLoading();
						return;
					}
		
					var param = {
						loginId : loginId,
						loginPwd : loginPwd,
						confirmFlag : confirmFlag,
						language : language
					};
					
					$.ajax({
						type : "POST",
						url : _CONTEXT_PATH_ + "/doLogin.do",
						data : param,
						success : function(response) {	
							errorCode = response.errorCode;
							if(errorCode !== "0") {
								fn_closeLoading();
								errorMsg = response.errorMsg;
								if(errorCode === "1") { //암호화 오류
									alert(errorMsg);
									window.location.reload(true);
								} else if(errorCode === "-1") { //중복로그인 confirm
									if(confirm(errorMsg) === true) {
										$("#confirmFlag").val("Y");
										fn_doLogin();
									}
								} else {
									alert(errorMsg);
								}
							} else {
								//로그인 성공시 쿠키값 저장
								if($("#saveId").prop("checked")) {
									fn_setCookie(_save_cookie_id_, loginId, 7);
								}
								//returnUrl이 있는지 확인
								if(typeof $("#mainFrm").find("input[name='returnUrl']") != "undefined") {
									var returnUrl = $("#mainFrm").find("input[name='returnUrl']").val();
									if(returnUrl != null &&  typeof returnUrl != "undefined" && returnUrl != "") {
										$("#mainFrm").attr("action", returnUrl);
									}
									$("input[name='returnUrl']").remove();
								}								 
								$("#mainFrm").submit();
							}
						},
						error : function(response) {
							console.log(response);
							errorMsg = "로그인 처리중 오류가 발생하였습니다.";
							if(language != "ko") {
								errorMsg = "An error occurred during login processing.";
							}
							alert(errorMsg);
							fn_closeLoading();
						}
					});
					
				}
			},
			error : function(res) {
				console.log(res);
				alert("로그인 암호화중 오류가 발생하였습니다.");
				fn_closeLoading();
			}
		});
	}
}


$(document).on("click", "#saveId", function(){
	if(!$(this).prop("checked")){
		fn_removeCookie(_save_cookie_id_);
	}
})

function fn_getCookie(name) {
	var value = document.cookie.match('(^|;) ?' + name + '=([^;]*)(;|$)');
	return value? value[2] : null;
}

function fn_setCookie(name, value, exp) {
	var date = new Date();
	date.setTime(date.getTime() + exp*24*60*60*1000);
	document.cookie = name + '=' + value + ';expires=' + date.toUTCString() + ';path=/';
}

function fn_removeCookie(name) {
	document.cookie = name + '=; expires=Thu, 01 Jan 1999 00:00:10 GMT;';
}

var _LOADING_TIMER_ = null;
function fn_openLoading() {
	if(!_login_) {
		_login_ = true;
		var loading = $("<div id='_LOADING_' class='loading'>");
		loading.append("<img src='"+_CONTEXT_PATH_+"/common/image/loading.gif' alt='loading'>");
		$("body").append(loading);
		try {
			if(_LOADING_TIMER_ != null) {
				clearTimeout(_LOADING_TIMER_);
			}
			_LOADING_TIMER_ = setTimeout(function(){
				fn_closeLoading();
			}, 10000);	
		} catch(e) {
			
		}
	}
}

function fn_closeLoading() {
	$("#_LOADING_").remove();
	_login_ = false;
}

function fn_isMobile() {
    return /Android|webOS|iPhone|iPod|BlackBerry|IEMobile|Opera Mini/i.test(navigator.userAgent);
}

function fn_removeIeInfo() {
	fn_setCookie(_ie_cookie_id_, "1", 7);
	$("#ie_error").remove();
}

function fn_isCookieEnabled() {
	var cookieEnabled = (navigator.cookieEnabled) ? true : false;
	// if not IE4+ nor NS6+
	if (typeof navigator.cookieEnabled == "undefined" && !cookieEnabled) {
		document.cookie = "testcookie";
		cookieEnabled = (document.cookie.indexOf("testcookie") != -1) ? true : false;
	}
	return cookieEnabled;
}