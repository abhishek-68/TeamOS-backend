package com.tos.TeamOS;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = "jwt.secret=test-only-signing-key-with-at-least-32-bytes")
class TeamOsApplicationTests {

	@Test
	void contextLoads() {
	}

}
