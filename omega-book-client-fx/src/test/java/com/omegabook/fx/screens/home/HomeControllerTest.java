package com.omegabook.fx.screens.home;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalTime;

import org.junit.jupiter.api.Test;

class HomeControllerTest {

	@Test
	void greetingDependsOnTimeOfDay() {
		assertEquals("Chào buổi sáng", HomeController.greetingFor(LocalTime.of(7, 30)));
		assertEquals("Chào buổi trưa", HomeController.greetingFor(LocalTime.of(12, 0)));
		assertEquals("Chào buổi chiều", HomeController.greetingFor(LocalTime.of(15, 0)));
		assertEquals("Chào buổi tối", HomeController.greetingFor(LocalTime.of(20, 0)));
	}

	@Test
	void callsPeopleByGivenName() {
		assertEquals("An", HomeController.lastName("Nguyễn Văn  An "));
		assertEquals("", HomeController.lastName(null));
	}
}
