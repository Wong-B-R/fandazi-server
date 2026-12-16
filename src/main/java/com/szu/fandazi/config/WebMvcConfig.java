package com.szu.fandazi.config;

import com.szu.fandazi.interceptor.LoginInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

	private final LoginInterceptor loginInterceptor;

	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		registry.addInterceptor(loginInterceptor)
				.addPathPatterns("/api/**")
				.excludePathPatterns(
						"/api/hello",
                        "/api/food/admin/login",
						"/api/auth/wechat/login",
						"/api/auth/wx-login",
						"/api/auth/phone/code",
						"/api/auth/phone/login",
						"/api/dev/**"
				);
	}

}
