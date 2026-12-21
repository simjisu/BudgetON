package com.budgeton.common.infra;

import com.budgeton.common.config.AwsConfig;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import java.util.HashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.exception.ApiCallAttemptTimeoutException;
import software.amazon.awssdk.core.exception.ApiCallTimeoutException;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AttributeType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.DeleteUserRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.GetUserRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.GetUserResponse;
import software.amazon.awssdk.services.cognitoidentityprovider.model.NotAuthorizedException;

/** AWS SDK로 Cognito를 부른다. 토큰은 로그에 남기지 않는다. */
@Component
public class AwsCognitoClient implements CognitoClient {

	private static final Logger log = LoggerFactory.getLogger(AwsCognitoClient.class);

	private final CognitoIdentityProviderClient client;
	/** 삭제 전용(재시도 없음·10초 제한). 없으면 기존 클라이언트로 바꿔 쓰지 않고 삭제를 실패시킨다 */
	private final ObjectProvider<CognitoIdentityProviderClient> deleteClient;
	/** 로컬용 가짜 삭제가 켜져 있으면 실제 삭제를 하지 않는다(가짜 삭제를 끼워 넣는 쪽이 빠졌을 때 진짜 계정이 지워지지 않게) */
	private final boolean localFakeDelete;

	public AwsCognitoClient(CognitoIdentityProviderClient client,
			@Qualifier(AwsConfig.COGNITO_DELETE_CLIENT) ObjectProvider<CognitoIdentityProviderClient> deleteClient,
			@Value("${budgeton.local-fake-cognito-delete:false}") boolean localFakeDelete) {
		this.client = client;
		this.deleteClient = deleteClient;
		this.localFakeDelete = localFakeDelete;
	}

	@Override
	public CognitoUserAttributes getUserAttributes(String accessToken) {
		GetUserResponse response;
		try {
			response = client.getUser(GetUserRequest.builder().accessToken(accessToken).build());
		} catch (NotAuthorizedException e) {
			throw new BusinessException(ErrorCode.UNAUTHORIZED);
		} catch (SdkException e) {
			log.warn("Cognito GetUser 실패: {}", e.getClass().getName());
			throw new BusinessException(ErrorCode.EXTERNAL_CALL_FAILED);
		}
		Map<String, String> attributes = new HashMap<>();
		for (AttributeType attribute : response.userAttributes()) {
			attributes.put(attribute.name(), attribute.value());
		}
		return new CognitoUserAttributes(attributes.get("email"), attributes.get("name"),
				attributes.get("phone_number"), attributes.get("nickname"));
	}

	@Override
	public void deleteUser(String accessToken) {
		if (localFakeDelete) {
			log.error("가짜 Cognito 삭제가 켜져 있어 실제 Cognito 삭제를 하지 않아요. 가짜 삭제 구현이 연결됐는지 확인해 주세요.");
			throw new BusinessException(ErrorCode.EXTERNAL_CALL_FAILED);
		}
		CognitoIdentityProviderClient deleter = deleteClient.getIfAvailable();
		if (deleter == null) {
			// 기존 클라이언트로 바꿔 쓰면 재시도가 되살아나므로 SDK를 부르지 않고 실패시킨다
			log.error("Cognito 삭제 전용 클라이언트({})가 없어 삭제하지 않아요", AwsConfig.COGNITO_DELETE_CLIENT);
			throw new BusinessException(ErrorCode.EXTERNAL_CALL_FAILED);
		}
		try {
			deleter.deleteUser(DeleteUserRequest.builder().accessToken(accessToken).build());
		} catch (NotAuthorizedException e) {
			throw new BusinessException(ErrorCode.UNAUTHORIZED);
		} catch (ApiCallTimeoutException | ApiCallAttemptTimeoutException e) {
			log.error("Cognito DeleteUser 시간 초과: 삭제 결과를 알 수 없어요. Cognito 계정이 이미 지워졌을 수 있으니 확인이 필요해요: {}",
					e.getClass().getName());
			throw new BusinessException(ErrorCode.EXTERNAL_CALL_FAILED);
		} catch (SdkException e) {
			log.warn("Cognito DeleteUser 실패: {}", e.getClass().getName());
			throw new BusinessException(ErrorCode.EXTERNAL_CALL_FAILED);
		}
	}
}
