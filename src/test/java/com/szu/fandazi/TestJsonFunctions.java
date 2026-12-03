package com.szu.fandazi;
import com.fasterxml.jackson.databind.*;
public final class TestJsonFunctions {
    private static final ObjectMapper JSON=new ObjectMapper();
    public static int contains(String raw,String value) throws Exception {
        if(raw==null || value==null)return 0;
        JsonNode source=JSON.readTree(raw),target=JSON.readTree(value);
        if(source.isArray()) { for(JsonNode node:source) if(node.equals(target))return 1;return 0; }
        return source.equals(target)?1:0;
    }
}
