package com.szu.fandazi;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles(resolver = MeetingTestProfiles.class)
class FandaziServerApplicationTests {

	@Test
	void contextLoads() {
	}

}
