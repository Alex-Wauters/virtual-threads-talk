package com.talks.demo.util;

import jakarta.enterprise.context.RequestScoped;

@RequestScoped
public class RequestContext {
    private ContextData contextData = new ContextData(null);

    public ContextData getContextData(){
        return this.contextData;
    }
    public void setContext(String userId){
        this.contextData = new ContextData(userId);
    }
}
