package com.budgeton.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.infra.FileStorage;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

// USR-04. 커밋 뒤 동작과 동시 요청을 보려고 테스트 트랜잭션을 걸지 않는다. 로컬 DB가 필요하고 만든 회원은 지운다.
@SpringBootTest
class ProfileImageUploadTest {

	static final String OLD_KEY = "profiles/test/old.jpg";

	@Autowired
	ProfileImageService service;

	@Autowired
	UserRepository userRepository;

	@Autowired
	TransactionTemplate tx;

	@Autowired
	Clock clock;

	@MockitoBean
	FileStorage fileStorage;

	Long userId;

	@BeforeEach
	void setUp() {
		User user = User.create("test-sub-photo-upload", "photo-upload@test.invalid",
				"나", null, "00000000160", OffsetDateTime.now(clock));
		user.changeProfileImage(OLD_KEY);
		userId = userRepository.save(user).getId();
	}

	@AfterEach
	void cleanUp() {
		userRepository.findById(userId).ifPresent(user -> userRepository.deleteById(userId));
	}

	static byte[] png() {
		return png(new BufferedImage(300, 200, BufferedImage.TYPE_INT_RGB));
	}

	static byte[] png(BufferedImage image) {
		try {
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			ImageIO.write(image, "png", out);
			return out.toByteArray();
		} catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	String savedKey() {
		return userRepository.findById(userId).orElseThrow().getProfileImageKey();
	}

	List<String> putKeys() {
		ArgumentCaptor<String> keys = ArgumentCaptor.forClass(String.class);
		verify(fileStorage, org.mockito.Mockito.atLeast(0)).put(keys.capture(), any(), anyString());
		return keys.getAllValues();
	}

	// ---- 정상 ----

	@Test
	void 올리면_400x400_JPG를_S3에_올리고_키를_바꾸고_이전_파일을_지운다() throws Exception {
		service.upload(userId, png());

		ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
		ArgumentCaptor<byte[]> content = ArgumentCaptor.forClass(byte[].class);
		verify(fileStorage).put(key.capture(), content.capture(), eq("image/jpeg"));
		assertThat(key.getValue()).matches("profiles/" + userId + "/[0-9a-f-]{36}\\.jpg");
		BufferedImage saved = ImageIO.read(new ByteArrayInputStream(content.getValue()));
		assertThat(saved.getWidth()).isEqualTo(400);
		assertThat(saved.getHeight()).isEqualTo(400);
		assertThat(savedKey()).isEqualTo(key.getValue());
		verify(fileStorage).delete(OLD_KEY);
	}

	@Test
	void 이전_사진이_없으면_지우지_않는다() {
		tx.executeWithoutResult(status -> userRepository.findById(userId).orElseThrow().removeProfileImage());

		service.upload(userId, png());

		assertThat(savedKey()).isNotNull().isNotEqualTo(OLD_KEY);
		verify(fileStorage, never()).delete(any());
	}

	@Test
	void 이전_파일은_커밋이_끝난_뒤에_지운다() {
		doAnswer(call -> {
			assertThat(savedKey()).isEqualTo(OLD_KEY); // 아직 DB는 그대로
			return null;
		}).when(fileStorage).put(anyString(), any(), anyString());

		service.upload(userId, png());

		verify(fileStorage).delete(OLD_KEY);
	}

	@Test
	void S3_호출은_DB_트랜잭션_밖에서_한다() {
		AtomicBoolean inTransaction = new AtomicBoolean(true);
		doAnswer(call -> {
			inTransaction.set(TransactionSynchronizationManager.isActualTransactionActive());
			return null;
		}).when(fileStorage).put(anyString(), any(), anyString());

		service.upload(userId, png());

		assertThat(inTransaction).isFalse();
	}

	// ---- 실패 ----

	@Test
	void 형식이_틀리면_INVALID_IMAGE이고_S3도_DB도_건드리지_않는다() {
		assertThatThrownBy(() -> service.upload(userId, "글자".getBytes()))
				.isInstanceOf(BusinessException.class)
				.extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(ErrorCode.INVALID_IMAGE);

		assertThat(savedKey()).isEqualTo(OLD_KEY);
		verify(fileStorage, never()).put(anyString(), any(), anyString());
		verify(fileStorage, never()).delete(any());
	}

	@Test
	void S3_올리기가_실패하면_EXTERNAL_CALL_FAILED이고_DB는_그대로_이전_파일도_안_지운다() {
		doThrow(new IllegalStateException("S3 실패")).when(fileStorage).put(anyString(), any(), anyString());

		assertThatThrownBy(() -> service.upload(userId, png()))
				.isInstanceOf(BusinessException.class)
				.extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(ErrorCode.EXTERNAL_CALL_FAILED);

		assertThat(savedKey()).isEqualTo(OLD_KEY);
		verify(fileStorage, never()).delete(any());
	}

	@Test
	void 올리는_도중_탈퇴로_회원이_사라졌으면_올린_파일을_지우고_USER_NOT_REGISTERED() {
		doAnswer(call -> {
			userRepository.deleteById(userId);
			return null;
		}).when(fileStorage).put(anyString(), any(), anyString());

		assertThatThrownBy(() -> service.upload(userId, png()))
				.isInstanceOf(BusinessException.class)
				.extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(ErrorCode.USER_NOT_REGISTERED);

		String uploaded = putKeys().get(0);
		verify(fileStorage).delete(uploaded);
		verify(fileStorage, never()).delete(OLD_KEY);
	}

	@Test
	void 이전_파일_삭제가_실패해도_올리기는_성공한다() {
		doThrow(new IllegalStateException("S3 실패")).when(fileStorage).delete(OLD_KEY);

		service.upload(userId, png());

		assertThat(savedKey()).isNotEqualTo(OLD_KEY);
	}

	// ---- 잠금과 동시 요청 ----

	@Test
	void 다른_요청이_회원_행을_잠그고_있으면_끝날_때까지_기다린다() throws Exception {
		CompletableFuture<Void> upload = new CompletableFuture<>();
		tx.executeWithoutResult(status -> {
			userRepository.findByIdForUpdate(userId).orElseThrow();
			CompletableFuture.runAsync(() -> service.upload(userId, png()))
					.whenComplete((v, e) -> {
						if (e == null) {
							upload.complete(null);
						} else {
							upload.completeExceptionally(e);
						}
					});
			assertThatThrownBy(() -> upload.get(700, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
		});

		upload.get(10, TimeUnit.SECONDS);
		assertThat(savedKey()).isNotEqualTo(OLD_KEY);
	}

	@Test
	void 기다리는_사이_다른_요청이_키를_바꾸면_바뀐_키를_읽어_그_파일을_지운다() throws Exception {
		String midKey = "profiles/test/mid.jpg";
		CompletableFuture<Void> upload = new CompletableFuture<>();
		tx.executeWithoutResult(status -> {
			User locked = userRepository.findByIdForUpdate(userId).orElseThrow();
			CompletableFuture.runAsync(() -> service.upload(userId, png()))
					.whenComplete((v, e) -> {
						if (e == null) {
							upload.complete(null);
						} else {
							upload.completeExceptionally(e);
						}
					});
			sleep(700); // 올리는 쪽이 잠금에서 기다리는 중
			locked.changeProfileImage(midKey);
		});

		upload.get(10, TimeUnit.SECONDS);

		verify(fileStorage).delete(midKey);
		verify(fileStorage, never()).delete(OLD_KEY);
	}

	static void sleep(long millis) {
		try {
			Thread.sleep(millis);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	/** 같은 회원이 사진을 동시에 두 번 올려도 마지막에 하나만 남고, 나머지 파일은 모두 지워진다 */
	@RepeatedTest(5)
	void 동시에_두_번_올려도_하나만_남고_나머지는_지운다() throws Exception {
		CyclicBarrier bothUploaded = new CyclicBarrier(2);
		doAnswer(call -> {
			bothUploaded.await(10, TimeUnit.SECONDS); // 두 요청의 S3 올리기를 겹친다
			return null;
		}).when(fileStorage).put(anyString(), any(), anyString());

		CompletableFuture<Void> first = CompletableFuture.runAsync(() -> service.upload(userId, png()));
		CompletableFuture<Void> second = CompletableFuture.runAsync(() -> service.upload(userId, png()));
		first.get(15, TimeUnit.SECONDS);
		second.get(15, TimeUnit.SECONDS);

		List<String> uploaded = putKeys();
		String finalKey = savedKey();
		assertThat(uploaded).hasSize(2).contains(finalKey);
		ArgumentCaptor<String> deleted = ArgumentCaptor.forClass(String.class);
		verify(fileStorage, org.mockito.Mockito.times(2)).delete(deleted.capture());
		List<String> expected = new ArrayList<>(uploaded);
		expected.remove(finalKey);
		expected.add(OLD_KEY);
		assertThat(deleted.getAllValues()).containsExactlyInAnyOrderElementsOf(expected);
	}

	/** 올리기와 기본 이미지로(USR-05)가 겹쳐도, 남는 파일과 DB가 어긋나지 않는다 */
	@RepeatedTest(5)
	void 올리기와_기본_이미지로가_겹쳐도_DB와_파일이_어긋나지_않는다() throws Exception {
		CyclicBarrier ready = new CyclicBarrier(2);
		List<String> deleted = Collections.synchronizedList(new ArrayList<>());
		doAnswer(call -> {
			deleted.add(call.getArgument(0));
			return null;
		}).when(fileStorage).delete(anyString());

		CompletableFuture<Void> upload = CompletableFuture.runAsync(() -> {
			await(ready);
			service.upload(userId, png());
		});
		CompletableFuture<Void> delete = CompletableFuture.runAsync(() -> {
			await(ready);
			service.delete(userId);
		});
		upload.get(15, TimeUnit.SECONDS);
		delete.get(15, TimeUnit.SECONDS);

		List<String> uploaded = putKeys();
		String finalKey = savedKey();
		assertThat(uploaded).hasSize(1);
		String newKey = uploaded.get(0);
		assertThat(deleted).doesNotHaveDuplicates().contains(OLD_KEY);
		if (finalKey == null) {
			assertThat(deleted).containsExactlyInAnyOrder(OLD_KEY, newKey); // 올린 뒤에 지움
		} else {
			assertThat(finalKey).isEqualTo(newKey);
			assertThat(deleted).containsExactly(OLD_KEY); // 지운 뒤에 올림
		}
	}

	static void await(CyclicBarrier barrier) {
		try {
			barrier.await(10, TimeUnit.SECONDS);
		} catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}
}
