package com.budgeton.ai.prompt;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * 프롬프트 문장을 resources/prompts/{name}.txt에서 읽는다(클래스설계서 10.4). 코드에 문장을 적지 않는다.
 * 한 번 읽은 파일은 기억해 둔다.
 */
@Component
public class PromptTemplateLoader {

	private static final Pattern SAFE_NAME = Pattern.compile("[a-z0-9][a-z0-9-]*");

	private final String directory;
	private final Map<String, String> cache = new ConcurrentHashMap<>();

	public PromptTemplateLoader() {
		this("prompts");
	}

	/** 시험에서 다른 폴더를 읽기 위한 생성자. */
	PromptTemplateLoader(String directory) {
		this.directory = directory;
	}

	/** name 예: "chat-system". 파일이 없거나 이름이 올바르지 않으면 IllegalStateException(서버 설정 오류). */
	public String load(String name) {
		if (name == null || !SAFE_NAME.matcher(name).matches()) {
			throw new IllegalStateException("프롬프트 이름이 올바르지 않습니다: " + name);
		}
		return cache.computeIfAbsent(name, this::read);
	}

	private String read(String name) {
		ClassPathResource resource = new ClassPathResource(directory + "/" + name + ".txt");
		if (!resource.exists()) {
			throw new IllegalStateException("프롬프트 파일이 없습니다: " + directory + "/" + name + ".txt");
		}
		try (InputStream in = resource.getInputStream()) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
