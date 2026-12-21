package com.budgeton.common.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 컨트롤러 인자에 로그인한 회원을 넣는다: {@code @LoginUser CurrentUser user}
 * 로그인 선택인 공개 API(PUB-01)는 {@code @LoginUser(required = false)}를 쓰고, 로그인 전이면 null을 받는다.
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface LoginUser {

	boolean required() default true;

}
