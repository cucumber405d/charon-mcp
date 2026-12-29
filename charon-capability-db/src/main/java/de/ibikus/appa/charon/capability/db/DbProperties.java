package de.ibikus.appa.charon.capability.db;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;

/**
 * Which database clients may read and, if {@code write} is enabled, change.
 *
 * @param enabled          {@code true} switches the capability on
 * @param url              JDBC URL, {@code jdbc:postgresql://host/database}
 * @param username         a role that has only the right to read; see {@link Database}
 * @param password         its password
 * @param schemas          the released schemas; a name without a schema is looked up in this order
 * @param catalogDirectory YAML files with the meaning of the tables; {@code null} for none
 * @param piiPattern       regular expression for the names of columns that are masked even if no YAML file mentions them
 * @param samples          rows of each table that the catalog shows, {@code 0} for none; personal data is masked
 * @param maxRows          upper limit for the rows of one result
 * @param maxResultSize    upper limit for the data the database may send for one query
 * @param statementTimeout after this time the database cancels a query
 * @param poolSize         most queries at the same time
 * @param write            the tool {@code db.execute}
 */
@ConfigurationProperties(prefix = "charon.capabilities.db")
public record DbProperties(@DefaultValue("false") boolean enabled, String url, String username, String password,
		@DefaultValue("public") List<String> schemas, Path catalogDirectory,
		@DefaultValue("(?i).*(mail|phone|birth|passw|secret|token|iban|passport|(first|last|sur)_?name).*") String piiPattern,
		@DefaultValue("3") int samples, @DefaultValue("200") int maxRows, @DefaultValue("2MB") DataSize maxResultSize,
		@DefaultValue("10s") Duration statementTimeout, @DefaultValue("4") int poolSize,
		@DefaultValue Write write) {

	/**
	 * @param enabled  {@code true} adds the tool
	 * @param username a role that may read and change exactly the tables meant for it, not the one for reading
	 * @param password its password
	 * @param maxRows  a statement that changes more rows is undone
	 */
	public record Write(@DefaultValue("false") boolean enabled, String username, String password,
			@DefaultValue("100") int maxRows) {

		/** Without the password. */
		@Override
		public String toString() {
			return "Write[enabled=" + enabled + ", username=" + username + ", maxRows=" + maxRows + "]";
		}
	}

	/** Without the password, and without the URL, which may contain one. */
	@Override
	public String toString() {
		return "DbProperties[enabled=" + enabled + ", username=" + username + ", schemas=" + schemas + ", write=" + write
				+ "]";
	}
}
