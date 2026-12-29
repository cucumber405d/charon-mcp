package de.ibikus.appa.charon.security;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Users of the login page (only with {@code mcp.auth.mode=oauth}).
 *
 * @param users people who may grant a client access
 */
@ConfigurationProperties(prefix = "mcp.security")
public record SecurityUsersProperties(@DefaultValue List<User> users) {

	public record User(String username, String password, @DefaultValue("USER") List<String> roles) {

		/** Without the password. */
		@Override
		public String toString() {
			return "User[" + username + "]";
		}
	}
}
