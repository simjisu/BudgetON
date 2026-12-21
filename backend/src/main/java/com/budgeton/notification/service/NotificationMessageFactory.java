package com.budgeton.notification.service;

import com.budgeton.notification.entity.NotificationType;
import com.budgeton.notification.event.NotificationEvent;
import com.budgeton.vote.entity.VoteStatus;
import com.budgeton.vote.entity.VoteType;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * 알림 문구 만들기(docs/api/09_알림명세.md, 와이어프레임 알림 문구). 종류마다 메서드가 있고 NotificationEvent를 돌려준다.
 * 서비스는 이 결과를 ApplicationEventPublisher로 발행하기만 한다(저장은 NotificationEventListener).
 *
 * 엔티티가 아니라 값(문자열·숫자)을 받는다. 트랜잭션 밖에서도 부를 수 있고 DB를 읽지 않는다.
 * 받는 사람마다 문장이 달라지는 알림(RESULT의 AI 동의, LIMIT_RENEW의 내 한도)은 달라지는 기준별로 나눠서 부른다.
 * body는 150자, detail은 500자 안에 들어온다(title은 고정 문구라 100자를 넘지 않는다). 길어질 수 있는 값(방 이름·투표 제목·사유·이름)만
 * 먼저 줄여서(…) 고정 문구와 숫자는 그대로 남긴다.
 */
@Component
public class NotificationMessageFactory {

	private static final int BODY_MAX = 150;
	private static final int DETAIL_MAX = 500;
	/** rooms.name·users.name은 20자까지, votes.reason은 60자까지 저장된다. */
	private static final int NAME_MAX = 20;
	private static final int REASON_MAX = 60;
	/** 투표 제목(displayTitle)은 서버가 만든 값이라 길이가 정해져 있지 않다. 한 줄(body)에 방 이름과 함께 들어간다. */
	private static final int VOTE_TITLE_MAX = 100;
	/** 소진율이 이보다 크면 '999%+'로 보인다(레퍼런스 pctTxt) */
	private static final int PERCENT_MAX = 999;
	private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
	private static final DateTimeFormatter MONTH_DAY = DateTimeFormatter.ofPattern("MM.dd");
	private static final DateTimeFormatter MONTH_DAY_TIME = DateTimeFormatter.ofPattern("MM.dd HH:mm");

	// ---------------------------------------------------------------- 소진율 경고 (EV-01)

	/**
	 * 전체 한도 소진율 80%·100% 경고. 소진율은 spent ÷ limit를 내림한 정수(%)로 보여 준다
	 * (경고는 금액으로 판단하므로 80% 경고가 '79%'로 보이지 않는다). 남은 금액은 0원 밑으로 내려가지 않는다.
	 *
	 * @param threshold 80 또는 100
	 */
	public NotificationEvent burnWarning(List<Long> userIds, Long roomId, Long roundId, String roomName, int threshold,
			long spent, long limit) {
		return new NotificationEvent(userIds, NotificationType.BURN_WARNING,
				"소진율 경고 " + threshold + "%",
				body(name(roomName) + " · 소진율 " + percentText(spent, limit)),
				detail("내 한도 " + won(limit) + " 중 " + won(spent) + "을 썼어요. 남은 금액은 " + won(remaining(spent, limit))
						+ "이에요."),
				roomId, roundId, null, null);
	}

	/** 카테고리 한도 소진율 80%·100% 경고. categoryLabel은 '식비'처럼 화면에 보이는 이름 */
	public NotificationEvent burnWarningCategory(List<Long> userIds, Long roomId, Long roundId, String roomName,
			String categoryLabel, int threshold, long spent, long limit) {
		return new NotificationEvent(userIds, NotificationType.BURN_WARNING,
				"소진율 경고 " + threshold + "%",
				body(name(roomName) + " · " + categoryLabel + " " + percentText(spent, limit)),
				detail(categoryLabel + " 한도 " + won(limit) + " 중 " + won(spent) + "을 썼어요. 남은 금액은 "
						+ won(remaining(spent, limit)) + "이에요."),
				roomId, roundId, null, null);
	}

	/**
	 * AI 지출 급증 경고. 퍼센트 값은 부르는 쪽이 화면에 보일 정수로 반올림해서 넘긴다.
	 *
	 * @param gapPoints       소진율 − 기간 진행률(%p)
	 * @param progressPercent 기간 진행률(%)
	 * @param burnPercent     소진율(%). 999가 넘으면 '999%+'로 보인다
	 * @param remaining       남은 금액(0원 아래는 0원)
	 * @param daysLeft        오늘을 포함한 남은 날
	 * @param perDay          하루 권장 금액
	 */
	public NotificationEvent aiSpike(List<Long> userIds, Long roomId, Long roundId, String roomName, int gapPoints,
			int progressPercent, int burnPercent, long remaining, int daysLeft, long perDay) {
		return new NotificationEvent(userIds, NotificationType.AI_SPIKE,
				"AI 경고 · 지출 급증",
				body(name(roomName) + " · 기간 진행보다 " + gapPoints + "%p 빨라요"),
				detail("기간은 " + progressPercent + "% 지났는데 소진율이 " + percentText(burnPercent) + "예요. 남은 금액은 "
						+ won(Math.max(remaining, 0)) + "이에요. 남은 " + daysLeft + "일 동안 하루 " + won(perDay)
						+ " 안에서 쓰면 성공할 수 있어요."),
				roomId, roundId, null, null);
	}

	// ---------------------------------------------------------------- 투표 (VOT-02·03, BT-01·02, ROM-06)

	/**
	 * 새 투표(VOT-02). 받는 사람은 제안자를 뺀 투표권자.
	 *
	 * @param displayTitle 투표 목록에 보이는 제목(VoteResponseDto.displayTitle과 같은 값)
	 * @param hours        투표 마감까지 남은 시간
	 */
	public NotificationEvent voteRequested(List<Long> userIds, Long roomId, Long roundId, Long voteId, String roomName,
			String displayTitle, String proposerName, String reason, VoteType voteType, int hours) {
		return new NotificationEvent(userIds, NotificationType.VOTE,
				"투표 요청",
				body(name(roomName) + " · " + voteTitle(displayTitle)),
				detail(name(proposerName) + " 님이 '" + cut(reason, REASON_MAX) + "'라며 " + voteTypeLabel(voteType)
						+ "를 요청했어요. " + hours + "시간 안에 투표해 주세요. 익명 투표예요."),
				roomId, roundId, voteId, null);
	}

	/**
	 * 투표 결론(VOT-03 전원 응답, BT-02 마감, DEM-03). 통과·폐기·응답 부족 무효만 받는다.
	 * 회차 종료 무효와 제안자 나감 무효는 별도 메서드를 쓴다.
	 */
	public NotificationEvent voteResult(List<Long> userIds, Long roomId, Long roundId, Long voteId, String roomName,
			String displayTitle, VoteStatus status, int yes, int no, int notVoted) {
		String result = switch (status) {
			case PASSED -> "통과했어요";
			case REJECTED -> "폐기됐어요";
			case INVALID_LOW_RESPONSE -> "응답이 부족해 무효가 됐어요";
			default -> throw new IllegalArgumentException("투표 결론 알림에 쓸 수 없는 상태: " + status);
		};
		return new NotificationEvent(userIds, NotificationType.VOTE,
				"투표 결과",
				body(name(roomName) + " · " + result),
				detail(voteTitle(displayTitle) + " 투표가 끝났어요. 찬성 " + yes + ", 반대 " + no + ", 미응답 " + notVoted
						+ ". " + result + "."),
				roomId, roundId, voteId, null);
	}

	/** 회차가 끝나서 무효가 된 투표(BT-01, DEM-01). roundNo는 끝난 회차의 번호 */
	public NotificationEvent voteInvalidRoundEnd(List<Long> userIds, Long roomId, Long roundId, Long voteId,
			String roomName, String displayTitle, int roundNo) {
		return new NotificationEvent(userIds, NotificationType.VOTE,
				"투표 결과",
				body(name(roomName) + " · 회차가 끝나 투표가 무효가 됐어요"),
				detail(voteTitle(displayTitle) + " 투표가 결론이 나기 전에 " + roundNo
						+ "번째 기간이 끝나 무효(회차 종료)가 됐어요. 필요하면 다음 기간에 다시 올려 주세요."),
				roomId, roundId, voteId, null);
	}

	/** 제안한 사람이 방을 나가서 무효가 된 투표(ROM-06, USR-10. 한도 올리기만) */
	public NotificationEvent voteInvalidProposerLeft(List<Long> userIds, Long roomId, Long roundId, Long voteId,
			String roomName, String displayTitle) {
		return new NotificationEvent(userIds, NotificationType.VOTE,
				"투표 결과",
				body(name(roomName) + " · 제안자가 나가 투표가 무효가 됐어요"),
				detail(voteTitle(displayTitle) + " 투표가 결론이 나기 전에 제안한 사람이 방을 나가 무효가 됐어요."),
				roomId, roundId, voteId, null);
	}

	/** 마감 12시간 전, 아직 투표하지 않은 사람에게(BT-02). closesAt은 한국 시간으로 바꿔서 보여 준다 */
	public NotificationEvent voteRemind(List<Long> userIds, Long roomId, Long roundId, Long voteId, String roomName,
			String displayTitle, OffsetDateTime closesAt) {
		return new NotificationEvent(userIds, NotificationType.VOTE_REMIND,
				"투표 마감 12시간 전",
				body(name(roomName) + " · " + voteTitle(displayTitle)),
				detail("아직 투표하지 않았어요. " + closesAt.atZoneSameInstant(SEOUL).format(MONTH_DAY_TIME)
						+ "까지 투표해 주세요. 익명 투표예요."),
				roomId, roundId, voteId, null);
	}

	// ---------------------------------------------------------------- 판정 뒤 (BT-01, DEM-02)

	/**
	 * 챌린지 결과(SUCCESS·FAIL만). AI 동의 여부로 문장이 달라지므로 동의한 사람과 아닌 사람을 나눠서 부른다.
	 *
	 * @param burnPercent       내 소진율(%) 정수. 사람마다 달라서 사람별로 부른다
	 * @param overCategoryLabels 한도를 넘은 카테고리 이름(없으면 빈 목록)
	 * @param aiConsent         받는 사람이 AI 분석에 동의했는지(동의하면 '리포트는 따로 알려 드릴게요' 문장이 붙는다)
	 */
	public NotificationEvent result(List<Long> userIds, Long roomId, Long roundId, Long resultId, String roomName,
			int roundNo, int burnPercent, List<String> overCategoryLabels, boolean success, boolean aiConsent) {
		String over = overCategoryLabels.isEmpty() ? ""
				: " · " + String.join("·", overCategoryLabels) + " 한도 초과";
		return new NotificationEvent(userIds, NotificationType.RESULT,
				"챌린지 결과",
				body(name(roomName) + " " + roundNo + "번째 기간 결과가 나왔어요"),
				detail(name(roomName) + " " + roundNo + "번째 기간이 끝났어요. 소진율 " + percentText(burnPercent) + over
						+ "로 " + (success ? "성공" : "실패") + "했어요. 결과 페이지에서 자세히 확인해 보세요."
						+ (aiConsent ? " AI 리포트는 만들어지면 따로 알려 드릴게요." : "")),
				roomId, roundId, null, resultId);
	}

	// ---------------------------------------------------------------- AI 리포트 (AS-01)

	/** AI 리포트가 만들어졌어요(처음 만들 때 한 번). 이동 대상은 리포트 화면이다. */
	public NotificationEvent reportDone(Long userId, Long roomId, Long roundId, Long resultId, String roomName,
			int roundNo) {
		String line = name(roomName) + " " + roundNo + "번째 기간 AI 리포트가 만들어졌어요";
		return new NotificationEvent(List.of(userId), NotificationType.REPORT, "AI 리포트", body(line),
				detail(line + ". 소비 원인과 개선안을 확인해 보세요."), roomId, roundId, null, resultId);
	}

	/** AI 리포트를 만들지 못했어요(자동 재시도까지 실패, 처음 만들 때 한 번). 이동 대상은 결과 페이지다. */
	public NotificationEvent reportFailed(Long userId, Long roomId, Long roundId, Long resultId, String roomName,
			int roundNo) {
		String line = name(roomName) + " " + roundNo + "번째 기간 AI 리포트를 만들지 못했어요";
		return new NotificationEvent(List.of(userId), NotificationType.REPORT, "AI 리포트", body(line),
				detail(line + ". 결과 페이지에서 [다시 시도]를 누르면 다시 만들 수 있어요."), roomId, roundId, null, resultId);
	}

	/**
	 * 다음 기간 한도 확인. 사람마다 한도가 달라서 한 명씩 부른다.
	 *
	 * @param startDate       다음 기간 시작일
	 * @param roundNo         다음 기간 번호
	 * @param limit           내 한도(전체)
	 * @param categoryLimits  카테고리 한도(이름 → 금액, 표시할 순서대로). 없으면 빈 Map
	 */
	public NotificationEvent limitRenew(Long userId, Long roomId, Long roundId, String roomName, LocalDate startDate,
			int roundNo, long limit, Map<String, Long> categoryLimits) {
		String categories = categoryLimits.isEmpty() ? ""
				: " (" + categoryLimits.entrySet().stream().map(e -> e.getKey() + " " + won(e.getValue()))
						.collect(Collectors.joining(" · ")) + ")";
		return new NotificationEvent(List.of(userId), NotificationType.LIMIT_RENEW,
				"다음 기간 한도 확인",
				body(name(roomName) + " · " + startDate.format(MONTH_DAY) + "부터 " + roundNo + "번째 30일 시작"),
				detail("지금 내 한도는 " + won(limit) + "이에요" + categories
						+ ". 바꾸지 않으면 이 한도로 자동 유지돼요. 시작 후 72시간까지는 투표 없이 바꿀 수 있어요."),
				roomId, roundId, null, null);
	}

	// ---------------------------------------------------------------- 방 소식 (ROM-05·06, USR-10, BT-03)

	/**
	 * 방이 곧 사라져요(BT-03, 방장 혼자인 방).
	 *
	 * @param lastDay 방이 사라지기 전 마지막 날('MM.DD 밤 12시까지'에 보이는 날)
	 * @param invite  초대방이면 true, 공개방이면 false
	 */
	public NotificationEvent roomExpiring(List<Long> userIds, Long roomId, Long roundId, String roomName,
			LocalDate lastDay, boolean invite) {
		String tip = invite ? "초대 코드·링크로 친구를 불러 보세요." : "공개방 목록에서 다른 사람이 참여할 수 있어요.";
		return new NotificationEvent(userIds, NotificationType.ROOM_EXPIRING,
				"방이 곧 사라져요",
				body(name(roomName) + " · 내일까지 참여자가 없으면 방이 사라져요"),
				detail(name(roomName) + "에 아직 다른 참여자가 없어요. " + lastDay.format(MONTH_DAY)
						+ " 밤 12시까지 아무도 참여하지 않으면 방이 사라져요. " + tip),
				roomId, roundId, null, null);
	}

	/**
	 * 방 소멸. 참여자가 나가거나 탈퇴해서 사라졌으면 leftCause=true, 아무도 참여하지 않아 사라졌으면 false(BT-03).
	 * roomId는 방이 지워질 수 있어 null로 보낼 수 있다(알림에는 값만 남고 이동 대상은 NONE).
	 * 이번 기간의 '방 소멸' 기록이 남는 경우에 쓴다. 남지 않으면 recorded를 받는 메서드를 쓴다.
	 */
	public NotificationEvent roomDissolved(List<Long> userIds, Long roomId, Long roundId, String roomName,
			boolean leftCause) {
		return roomDissolved(userIds, roomId, roundId, roomName, leftCause, true);
	}

	/** 방 소멸. 시작 전에 사라져 이번 기간 기록이 남지 않으면 recorded=false(상세에서 기록 안내를 뺀다). */
	public NotificationEvent roomDissolved(List<Long> userIds, Long roomId, Long roundId, String roomName,
			boolean leftCause, boolean recorded) {
		String body = leftCause ? "참여자가 나가서 " + name(roomName) + " 방이 사라졌어요"
				: "참여자가 없어 " + name(roomName) + " 방이 사라졌어요";
		return new NotificationEvent(userIds, NotificationType.ROOM_DISSOLVED,
				"방 소멸",
				body(body),
				detail(body + (recorded ? ". 이번 기간은 기록에 '방 소멸'로 남고, " : ". ")
						+ "지난 기간 결과와 AI 리포트는 기록에서 계속 볼 수 있어요."),
				roomId, roundId, null, null);
	}

	/** 방장 양도(ROM-05): 이전 방장이 직접 넘겨줬을 때 */
	public NotificationEvent ownerTransferred(Long newOwnerId, Long roomId, Long roundId, String roomName,
			String previousOwnerName) {
		return ownerChanged(newOwnerId, roomId, roundId, roomName,
				name(previousOwnerName) + " 님이 방장을 넘겨줘서 " + name(roomName) + "의 방장이 됐어요.");
	}

	/** 방장 자동 승계(ROM-06, USR-10): 이전 방장이 방을 나가서 */
	public NotificationEvent ownerSucceeded(Long newOwnerId, Long roomId, Long roundId, String roomName) {
		return ownerChanged(newOwnerId, roomId, roundId, roomName,
				"이전 방장이 방을 나가서 " + name(roomName) + "의 방장이 됐어요.");
	}

	private NotificationEvent ownerChanged(Long newOwnerId, Long roomId, Long roundId, String roomName, String detail) {
		return new NotificationEvent(List.of(newOwnerId), NotificationType.OWNER_CHANGED,
				"방장 넘겨받음",
				body(name(roomName) + " · 방장이 됐어요"),
				detail(detail),
				roomId, roundId, null, null);
	}

	// ---------------------------------------------------------------- 공통

	private static String voteTypeLabel(VoteType type) {
		return switch (type) {
			case LIMIT_UP -> "한도 올리기";
			case RULE_CHANGE -> "기존 규칙 바꾸기";
			case RULE_ADD -> "새 규칙 추가";
		};
	}

	/** 36000 → "36,000원" */
	private static String won(long amount) {
		return String.format(Locale.KOREA, "%,d원", amount);
	}

	private static long remaining(long spent, long limit) {
		return Math.max(limit - spent, 0);
	}

	/** 소진율을 내림한 정수(%)로 보여 준다. 999%를 넘으면 '999%+'. 한도는 1원 이상이다(DB 제약) */
	private static String percentText(long spent, long limit) {
		if (spent / limit > PERCENT_MAX / 100) {
			return percentText(PERCENT_MAX + 1);
		}
		return percentText((int) (spent * 100 / limit));
	}

	private static String percentText(int percent) {
		return percent > PERCENT_MAX ? PERCENT_MAX + "%+" : percent + "%";
	}

	private static String name(String value) {
		return cut(value, NAME_MAX);
	}

	private static String voteTitle(String value) {
		return cut(value, VOTE_TITLE_MAX);
	}

	private static String body(String value) {
		return cut(value, BODY_MAX);
	}

	private static String detail(String value) {
		return cut(value, DETAIL_MAX);
	}

	/** max자를 넘으면 끝을 …로 줄인다 */
	private static String cut(String value, int max) {
		if (value.length() <= max) {
			return value;
		}
		return value.substring(0, max - 1) + "…";
	}
}
