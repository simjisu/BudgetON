package com.budgeton.common.infra;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import java.util.HashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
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
	/** 로컬용 가짜 삭제가 켜져 있으면 실제 삭제를 하지 않는다(가짜 삭제를 끼워 넣는 쪽이 빠졌을 때 진짜 계정이 지워지지 않게) */
	private final boolean localFakeDelete;

	public AwsCognitoClient(CognitoIdentityProviderClient client,
			@Value("${budgeton.local-fake-cognito-delete:false}") boolean localFakeDelete) {
		this.client = client;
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
		try {
			client.deleteUser(DeleteUserRequest.builder().accessToken(accessToken).build());
		} catch (NotAuthorizedException e) {
			throw new BusinessException(ErrorCode.UNAUTHORIZED);
		} catch (SdkException e) {
			log.warn("Cognito DeleteUser 실패: {}", e.getClass().getName());
			throw new BusinessException(ErrorCode.EXTERNAL_CALL_FAILED);
		}
	}
}
