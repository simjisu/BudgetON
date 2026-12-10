package com.budgeton.common.infra;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import java.util.HashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AttributeType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.GetUserRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.GetUserResponse;
import software.amazon.awssdk.services.cognitoidentityprovider.model.NotAuthorizedException;

/** AWS SDK로 Cognito를 부른다. 토큰은 로그에 남기지 않는다. */
@Component
public class AwsCognitoClient implements CognitoClient {

	private static final Logger log = LoggerFactory.getLogger(AwsCognitoClient.class);

	private final CognitoIdentityProviderClient client;

	public AwsCognitoClient(CognitoIdentityProviderClient client) {
		this.client = client;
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
}
