package de.ibikus.appa.charon.security;

import org.springframework.security.oauth2.server.authorization.InMemoryOAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsent;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsentService;

/**
 * Remembers in memory what users have allowed, but not for clients with a metadata document: another program on the
 * computer of the user could use the same id, so the user has to see each login.
 */
final class RememberedConsents implements OAuth2AuthorizationConsentService {

	private final OAuth2AuthorizationConsentService consents = new InMemoryOAuth2AuthorizationConsentService();

	@Override
	public void save(OAuth2AuthorizationConsent consent) {
		if (!ClientDocument.isDocumentUrl(consent.getRegisteredClientId())) {
			consents.save(consent);
		}
	}

	@Override
	public void remove(OAuth2AuthorizationConsent consent) {
		consents.remove(consent);
	}

	@Override
	public OAuth2AuthorizationConsent findById(String registeredClientId, String principalName) {
		return consents.findById(registeredClientId, principalName);
	}
}
