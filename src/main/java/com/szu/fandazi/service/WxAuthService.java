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
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Arrays;

/**
 * 微信 code2session 换取 openid（保留旧微信登录接口的兼容）。
 * 本地/测试环境未配置 wx.secret 时，按 code 生成稳定的测试 openid，便于联调。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WxAuthService {

	private final Environment environment;
	private final ObjectMapper objectMapper;
	private final RestClient restClient = buildRestClient();

	@Value("${wx.appid:}")
	private String appid;

	@Value("${wx.secret:}")
	private String secret;

	public String resolveOpenid(String code) {
		if (secret == null || secret.isBlank()) {
			if (Arrays.asList(environment.getActiveProfiles()).contains("local")
					|| Arrays.asList(environment.getActiveProfiles()).contains("test")) {
				log.warn("wx.secret 未配置，按 code 生成独立测试 openid（仅本地/测试环境）");
				return "dev_openid_" + Integer.toHexString(code.hashCode());
			}
			throw new BizException(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_ERROR, "微信登录未配置");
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
				throw new BizException(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_WECHAT_CODE, "微信 code 无效");
			}
			return openid;
		} catch (BizException e) {
			throw e;
		} catch (Exception e) {
			log.error("调用微信 jscode2session 失败", e);
			throw new BizException(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_ERROR, "微信登录失败");
		}
	}

	private static RestClient buildRestClient() {
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
				HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build());
		factory.setReadTimeout(Duration.ofSeconds(5));
		return RestClient.builder().requestFactory(factory).build();
	}
}
