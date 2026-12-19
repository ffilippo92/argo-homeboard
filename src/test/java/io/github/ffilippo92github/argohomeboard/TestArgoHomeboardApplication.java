package io.github.ffilippo92github.argohomeboard;

import org.springframework.boot.SpringApplication;

public class TestArgoHomeboardApplication {

	public static void main(String[] args) {
		SpringApplication.from(ArgoHomeboardApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
