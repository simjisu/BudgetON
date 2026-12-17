package com.budgeton.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.budgeton.common.config.AwsProperties;
import com.budgeton.common.infra.FileStorage;
import com.budgeton.common.infra.ProfileImageProcessor;
import com.budgeton.user.repository.UserRepository;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class ProfileImageServiceTest {

	FileStorage fileStorage = mock(FileStorage.class);

	ProfileImageService service = new ProfileImageService(fileStorage, mock(UserRepository.class),
			new AwsProperties("us-east-1", "test-bucket", null, null, Duration.ofHours(1)), new ProfileImageProcessor(),
			new TransactionTemplate(mock(PlatformTransactionManager.class)));

	@Test
	void 사진_키가_없으면_서명하지_않고_null() {
		assertThat(service.urlOf(null)).isNull();
		verifyNoInteractions(fileStorage);
	}

	@Test
	void 사진_키가_있으면_설정의_1시간으로_서명_주소를_받는다() {
		when(fileStorage.presignedGetUrl(any(), any())).thenReturn("https://signed/abc");

		assertThat(service.urlOf("profiles/1/abc.jpg")).isEqualTo("https://signed/abc");
		verify(fileStorage).presignedGetUrl("profiles/1/abc.jpg", Duration.ofHours(1));
	}
}
