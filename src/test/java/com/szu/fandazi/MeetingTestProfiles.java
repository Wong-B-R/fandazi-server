package com.szu.fandazi;

import org.springframework.test.context.ActiveProfilesResolver;

/**
 * 测试 profile 解析器：
 * 默认 test（H2 内存库，随时可跑）；
 * 加 -Dmeeting.test.profile=mysql-it 时切到真实 MySQL 8（application-mysql-it.yml）。
 */
public class MeetingTestProfiles implements ActiveProfilesResolver {

	@Override
	public String[] resolve(Class<?> testClass) {
		return new String[] { System.getProperty("meeting.test.profile", "test") };
	}
}
