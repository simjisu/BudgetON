package com.budgeton.ai.prompt;

import com.budgeton.ai.dto.AiChatContextDto;
import com.budgeton.ai.dto.RoomContextDto;
import com.budgeton.common.enums.Category;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * AI 도우미 프롬프트 만들기. 문장은 resources/prompts/chat-*.txt에 있고, 여기서는 모은 숫자를 글로 바꿔 끼운다.
 * 받는 값은 질문한 본인의 숫자뿐이라 이름·이메일·전화번호·소카테고리·다른 참여자 값은 들어갈 수 없다
 * (개인정보 처리방침 제6조). 자리표시자는 한 번에 바꿔서, 방 이름이나 질문 안의 {{...}}가 다시 바뀌지 않는다.
 */
@Component
public class ChatPromptBuilder {

	/** Gemini에 보낼 시스템 글과 사용자 글 */
	public record Prompt(String system, String user) {
	}

	private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{([^}]+)}}");
	private static final int ROOM_NAME_MAX = 30;

	private final PromptTemplateLoader loader;

	public ChatPromptBuilder(PromptTemplateLoader loader) {
		this.loader = loader;
	}

	/** 질문은 사용자 글에만 넣고 시스템 글에는 섞지 않는다. 앞 대화는 받지 않는다(질문마다 따로 보낸다). */
	public Prompt build(AiChatContextDto context, String question) {
		Map<String, String> values = Map.of(
				"오늘", context.today().toString(),
				"방", rooms(context.rooms()),
				"카테고리", categories(context.last30ByCategory()),
				"주별", weeks(context.last30ByWeek()),
				"평균", won(context.last30DailyAverage()),
				"직전", previous(context.previous30ByCategory()),
				"질문", question);
		return new Prompt(loader.load("chat-system"), fill(loader.load("chat-user"), values));
	}

	private static String fill(String template, Map<String, String> values) {
		Matcher m = PLACEHOLDER.matcher(template);
		StringBuilder out = new StringBuilder();
		while (m.find()) {
			m.appendReplacement(out, Matcher.quoteReplacement(values.getOrDefault(m.group(1), "")));
		}
		m.appendTail(out);
		return out.toString();
	}

	private static String rooms(List<RoomContextDto> rooms) {
		if (rooms.isEmpty()) {
			return "참여 중인 방이 없어요.";
		}
		return rooms.stream().map(ChatPromptBuilder::room).collect(Collectors.joining("\n"));
	}

	private static String room(RoomContextDto r) {
		String limits = r.categoryLimits().isEmpty() ? "없음" : categories(r.categoryLimits());
		return "- 방 '" + safeName(r.roomName()) + "' " + r.dayNo() + "일째 · 내 총 한도 " + won(r.limitAmount())
				+ " · 소진율 " + r.burnRate().toPlainString() + "% · 남은 금액 " + won(r.remainingAmount())
				+ " · 카테고리 한도 " + limits;
	}

	/** 방 이름은 다른 참여자가 정했을 수 있으므로 줄바꿈·따옴표·자리표시자를 없애고 짧게 자른다 */
	private static String safeName(String name) {
		String flat = name == null ? "" : name.replaceAll("[\\r\\n\\t'{}]+", " ").trim();
		return flat.length() > ROOM_NAME_MAX ? flat.substring(0, ROOM_NAME_MAX) : flat;
	}

	private static String categories(Map<Category, Long> amounts) {
		if (amounts.isEmpty()) {
			return "지출 없음";
		}
		return amounts.entrySet().stream().map(e -> e.getKey().label() + " " + won(e.getValue()))
				.collect(Collectors.joining(", "));
	}

	private static String weeks(List<Long> weeks) {
		if (weeks.isEmpty()) {
			return "지출 없음";
		}
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < weeks.size(); i++) {
			sb.append(i == 0 ? "" : ", ").append(i + 1).append("주차 ").append(won(weeks.get(i)));
		}
		return sb.toString();
	}

	private static String previous(Map<Category, Long> previous) {
		return previous == null ? "" : "\n직전 30일 지출(대카테고리별)\n" + categories(previous) + "\n";
	}

	private static String won(long amount) {
		return String.format("%,d원", amount);
	}
}
