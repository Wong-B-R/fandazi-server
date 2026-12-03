package com.szu.fandazi.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class MailService {

	private final ObjectProvider<JavaMailSender> mailSenderProvider;

	@Value("${spring.mail.host:}")
	private String host;

	@Value("${spring.mail.username:}")
	private String username;

	@Value("${app.mail.from:}")
	private String from;

	public void sendCampusCode(String email, String code) {
		if (host == null || host.isBlank()) {
			log.warn("SMTP 未配置，校园邮箱验证码 email={}, code={}", email, code);
			return;
		}
		JavaMailSender sender = mailSenderProvider.getIfAvailable();
		if (sender == null) {
			log.warn("JavaMailSender 不可用，校园邮箱验证码 email={}, code={}", email, code);
			return;
		}
		SimpleMailMessage message = new SimpleMailMessage();
		String fromAddress = from == null || from.isBlank() ? username : from;
		if (fromAddress != null && !fromAddress.isBlank()) {
			message.setFrom(fromAddress);
		}
		message.setTo(email);
		message.setSubject("饭搭子校园邮箱验证码");
		message.setText("你的校园邮箱验证码是：" + code + "，5 分钟内有效。请勿泄露。");
		sender.send(message);
	}
}
