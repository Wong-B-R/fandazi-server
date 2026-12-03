package com.szu.fandazi.dto;
import com.fasterxml.jackson.databind.JsonNode;
public record SpinRequest(JsonNode excludeCanteenIds) {}
