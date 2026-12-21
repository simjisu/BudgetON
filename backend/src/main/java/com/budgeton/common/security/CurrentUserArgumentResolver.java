package com.budgeton.common.security;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import org.springframework.core.MethodParameter;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

@Component
public class CurrentUserArgumentResolver implements HandlerMethodArgumentResolver {

	private final CurrentUserResolver currentUserResolver;

	public CurrentUserArgumentResolver(CurrentUserResolver currentUserResolver) {
		this.currentUserResolver = currentUserResolver;
	}

	@Override
	public boolean supportsParameter(MethodParameter parameter) {
		return parameter.hasParameterAnnotation(LoginUser.class)
				&& parameter.getParameterType() == CurrentUser.class;
	}

	@Override
	public CurrentUser resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
			NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
		boolean required = parameter.getParameterAnnotation(LoginUser.class).required();
		if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken token) {
			CurrentUser user = currentUserResolver.find(token.getToken()).orElse(null);
			if (user == null && required) {
				throw new BusinessException(ErrorCode.USER_NOT_REGISTERED);
			}
			return user;
		}
		if (required) {
			throw new BusinessException(ErrorCode.UNAUTHORIZED);
		}
		return null;
	}

}
