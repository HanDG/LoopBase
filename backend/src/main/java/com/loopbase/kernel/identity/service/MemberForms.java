package com.loopbase.kernel.identity.service;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Set;

public final class MemberForms {
    private MemberForms() { }
    public static void fields(JsonNode form,Set<String> allowed) {
        if(form==null || !form.isObject()) throw new MemberAccessException(400,"请填写表单");
        form.fieldNames().forEachRemaining(k->{if(!allowed.contains(k)) throw new MemberAccessException(400,"不支持的表单字段："+k);});
    }
    public static String text(JsonNode form,String key,int max,boolean required) {
        JsonNode n=form.get(key);
        if(n!=null && !n.isNull() && !n.isTextual()) throw new MemberAccessException(400,"表单文字格式错误："+key);
        String value=n==null || n.isNull()?"":n.asText().trim();
        if(value.length()>max || (required && value.isBlank())) throw new MemberAccessException(400,"请核对"+key+"，最多 "+max+" 字");
        return value;
    }
    public static String operation(JsonNode form) { return text(form,"operationId",80,true); }
}
