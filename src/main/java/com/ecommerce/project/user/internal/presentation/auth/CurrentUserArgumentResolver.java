package com.ecommerce.project.user.internal.presentation.auth;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.user.internal.exception.UserErrorCode;
import org.springframework.core.MethodParameter;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.bind.support.WebDataBinderFactory;

public class CurrentUserArgumentResolver implements HandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(final MethodParameter parameter) {
        return parameter.hasParameterAnnotation(CurrentUser.class)
                && parameter.getParameterType() == AuthenticatedUser.class;
    }

    @Override
    public Object resolveArgument(
            final MethodParameter parameter,
            final ModelAndViewContainer container,
            final NativeWebRequest request,
            final WebDataBinderFactory binderFactory) {
        Object user = request.getAttribute(AuthenticatedUser.ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);
        if (user instanceof AuthenticatedUser) {
            return user;
        }
        throw new BusinessException(UserErrorCode.UNAUTHENTICATED);
    }
}
