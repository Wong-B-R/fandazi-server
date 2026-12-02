package com.szu.fandazi.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.szu.fandazi.common.BizException;
import com.szu.fandazi.common.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.Arrays;

@Slf4j
@Service
@RequiredArgsConstructor
public class WxAuthService {

	private final Environment environment;
	private final ObjectMapper objectMapper;
	private final RestClient restClient = RestClient.create();

	@Value("${wx.appid}")
	private String appid;

	@Value("${wx.secret:}")
	private String secret;

	public String resolveOpenid(String code) {
		if (secret == null || secret.isBlank()) {
			if (Arrays.asList(environment.getActiveProfiles()).contains("local")) {
				log.warn("wx.secret 未配置，local 环境使用固定测试 openid");
				return "dev_openid";
			}
			throw new BizException(HttpStatus.SERVICE_UNAVAILABLE, ErrorCode.WX_NOT_CONFIGURED, "微信登录未配置");
		}
		try {
			String body = restClient.get()
					.uri("https://api.weixin.qq.com/sns/jscode2session"
									+ "?appid={appid}&secret={secret}&js_code={code}&grant_type=authorization_code",
							appid, secret, code)
					.retrieve()
					.body(String.class);
			JsonNode node = objectMapper.readTree(body);
			String openid = node.path("openid").asText(null);
			if (openid == null || openid.isBlank()) {
				log.warn("微信登录失败 code={}, response={}", code, body);
				throw BizException.unauthorized("微信登录失败");
			}
			return openid;
		} catch (BizException e) {
			throw e;
		} catch (Exception e) {
			log.error("调用微信 jscode2session 失败", e);
			throw new BizException(HttpStatus.BAD_GATEWAY, ErrorCode.WX_LOGIN_FAILED, "微信登录失败");
		}
	}

}
