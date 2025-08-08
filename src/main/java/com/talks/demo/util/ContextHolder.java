package com.talks.demo.util;

import java.util.concurrent.Callable;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.control.ActivateRequestContext;

@ApplicationScoped
public class ContextHolder {

    public final static ScopedValue<ContextData> SCOPED_CONTEXT = ScopedValue.newInstance();
    private final RequestContext requestContext;

    public ContextHolder(RequestContext requestContext) {this.requestContext = requestContext;}

    @ActivateRequestContext
    public ContextData getRequestContext() {
        if (SCOPED_CONTEXT.isBound())
            return SCOPED_CONTEXT.get();
        return requestContext.getContextData();
    }

    public <T> T withContextInScope(Callable<T> operation) throws Exception {
        if (SCOPED_CONTEXT.isBound()) {
            return operation.call();
        }
        return ScopedValue.callWhere(SCOPED_CONTEXT, requestContext.getContextData(), operation);
    }
}
