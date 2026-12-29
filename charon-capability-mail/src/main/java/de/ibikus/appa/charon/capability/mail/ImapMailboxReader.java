package de.ibikus.appa.charon.capability.mail;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import jakarta.mail.FetchProfile;
import jakarta.mail.Flags;
import jakarta.mail.Folder;
import jakarta.mail.FolderNotFoundException;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Store;
import jakarta.mail.UIDFolder;
import jakarta.mail.search.AndTerm;
import jakarta.mail.search.BodyTerm;
import jakarta.mail.search.ComparisonTerm;
import jakarta.mail.search.FlagTerm;
import jakarta.mail.search.FromStringTerm;
import jakarta.mail.search.HeaderTerm;
import jakarta.mail.search.OrTerm;
import jakarta.mail.search.ReceivedDateTerm;
import jakarta.mail.search.RecipientStringTerm;
import jakarta.mail.search.SearchTerm;
import jakarta.mail.search.SubjectTerm;

/** The mailbox over IMAP. Folders are opened read-only, and the server does the searching. */
final class ImapMailboxReader implements MailboxReader {

	private static final int MAX_THREAD = 20;
	private static final Pattern ID = Pattern.compile("<[^<>\\s]{5,500}>");
	private static final String MESSAGE_ID = "Message-ID";
	private static final String REFERENCES = "References";
	private static final String IN_REPLY_TO = "In-Reply-To";

	/** Something to do with an open folder. */
	@FunctionalInterface
	private interface Work<T> {
		T with(Folder folder) throws MessagingException;
	}

	private final MailSessions sessions;
	private final List<String> folders;
	private final int maxTextLength;

	ImapMailboxReader(MailSessions sessions, MailProperties properties) {
		if (properties.folders().isEmpty()) {
			throw new IllegalArgumentException("charon.capabilities.mail.folders is empty");
		}
		this.sessions = sessions;
		this.folders = List.copyOf(properties.folders());
		this.maxTextLength = properties.maxTextLength();
	}

	@Override
	public List<String> folders() {
		return folders;
	}

	@Override
	public Hits search(MailQuery query) {
		String name = released(query.folder());
		SearchTerm term = term(query);
		return sessions.mailbox(store -> open(store, name, folder -> {
			// In the order of arrival
			Message[] found = term == null ? folder.getMessages() : folder.search(term);
			Message[] newest = Arrays.copyOfRange(found, Math.max(0, found.length - query.limit()), found.length);
			fetch(folder, newest);
			List<MailSummary> mails = new ArrayList<>();
			for (Message message : newest) {
				mails.add(summary(name, folder, message));
			}
			return new Hits(mails.reversed(), found.length);
		}));
	}

	@Override
	public MailMessage read(String folderName, long uid) {
		String name = released(folderName);
		return sessions.mailbox(store -> open(store, name, folder -> message(name, folder, find(folder, uid), maxTextLength)));
	}

	@Override
	public List<MailMessage> thread(String folderName, long uid) {
		String name = released(folderName);
		// Several mails, and they quote each other
		int length = Math.max(1, maxTextLength / 4);
		return sessions.mailbox(store -> {
			MailMessage start = open(store, name, folder -> message(name, folder, find(folder, uid), length));
			String root = open(store, name, folder -> root(find(folder, uid)));
			if (root == null) {
				return List.of(start);
			}
			SearchTerm related = new OrTerm(new SearchTerm[] { new HeaderTerm(MESSAGE_ID, root),
					new HeaderTerm(REFERENCES, root), new HeaderTerm(IN_REPLY_TO, root) });
			List<MailMessage> thread = new ArrayList<>(List.of(start));
			for (String each : folders) {
				thread.addAll(open(store, each, folder -> {
					Message[] found = folder.search(related);
					List<MailMessage> messages = new ArrayList<>();
					for (int i = Math.max(0, found.length - MAX_THREAD); i < found.length; i++) {
						if (!each.equals(name) || uid(folder, found[i]) != uid) {
							messages.add(message(each, folder, found[i], length));
						}
					}
					return messages;
				}));
			}
			List<MailMessage> sorted = thread.stream().sorted(Comparator.comparing(mail -> mail.summary().received(),
					Comparator.nullsFirst(Comparator.naturalOrder()))).toList();
			return sorted.subList(Math.max(0, sorted.size() - MAX_THREAD), sorted.size());
		});
	}

	/** The first mail of the conversation, {@code null} if the mail does not say. */
	private static String root(Message message) throws MessagingException {
		for (String name : new String[] { REFERENCES, IN_REPLY_TO, MESSAGE_ID }) {
			String[] values = message.getHeader(name);
			// The search is for a part of the header: a short made-up id would find mails of other conversations
			Matcher id = ID.matcher(values == null ? "" : values[0]);
			if (id.find()) {
				return id.group();
			}
		}
		return null;
	}

	private String released(String folder) {
		if (!folders.contains(folder)) {
			throw new MailException("Unknown folder: " + folder + ". Available: " + String.join(", ", folders));
		}
		return folder;
	}

	private static <T> T open(Store store, String name, Work<T> work) throws MessagingException {
		try (Folder folder = store.getFolder(name)) {
			folder.open(Folder.READ_ONLY);
			return work.with(folder);
		} catch (FolderNotFoundException e) {
			throw new MailException("The mail server has no folder " + name, e);
		}
	}

	private static Message find(Folder folder, long uid) throws MessagingException {
		Message message = ((UIDFolder) folder).getMessageByUID(uid);
		if (message == null) {
			throw new MailNotFoundException(folder.getFullName(), uid);
		}
		return message;
	}

	private static void fetch(Folder folder, Message... messages) throws MessagingException {
		FetchProfile profile = new FetchProfile();
		profile.add(FetchProfile.Item.ENVELOPE);
		profile.add(FetchProfile.Item.FLAGS);
		profile.add(UIDFolder.FetchProfileItem.UID);
		folder.fetch(messages, profile);
	}

	private static SearchTerm term(MailQuery query) {
		List<SearchTerm> terms = new ArrayList<>();
		if (query.text() != null) {
			terms.add(new OrTerm(new SearchTerm[] { new BodyTerm(query.text()), new SubjectTerm(query.text()),
					new FromStringTerm(query.text()) }));
		}
		if (query.from() != null) {
			terms.add(new FromStringTerm(query.from()));
		}
		if (query.to() != null) {
			terms.add(new OrTerm(new RecipientStringTerm(Message.RecipientType.TO, query.to()),
					new RecipientStringTerm(Message.RecipientType.CC, query.to())));
		}
		if (query.subject() != null) {
			terms.add(new SubjectTerm(query.subject()));
		}
		if (query.since() != null) {
			terms.add(new ReceivedDateTerm(ComparisonTerm.GE, date(query.since())));
		}
		if (query.before() != null) {
			terms.add(new ReceivedDateTerm(ComparisonTerm.LT, date(query.before())));
		}
		if (query.unread() != null) {
			terms.add(new FlagTerm(new Flags(Flags.Flag.SEEN), !query.unread()));
		}
		return terms.isEmpty() ? null : new AndTerm(terms.toArray(SearchTerm[]::new));
	}

	/** IMAP searches by day; the library takes the day in the default time zone. */
	private static Date date(LocalDate day) {
		return Date.from(day.atStartOfDay(ZoneId.systemDefault()).toInstant());
	}

	private MailMessage message(String name, Folder folder, Message message, int maxLength)
			throws MessagingException {
		MessageText text = MessageText.of(message, maxLength);
		return new MailMessage(summary(name, folder, message), addresses(message, "Cc"), text.text(), text.truncated(),
				text.attachments());
	}

	private static MailSummary summary(String name, Folder folder, Message message) throws MessagingException {
		long uid = uid(folder, message);
		Instant received = message.getReceivedDate() == null ? null : message.getReceivedDate().toInstant();
		return new MailSummary(name, uid, MailUris.toUri(name, uid), String.join(", ", addresses(message, "From")),
				addresses(message, "To"), message.getSubject() == null ? "" : MessageText.decode(message.getSubject()),
				received, !message.isSet(Flags.Flag.SEEN));
	}

	private static long uid(Folder folder, Message message) throws MessagingException {
		return ((UIDFolder) folder).getUID(message);
	}

	private static List<String> addresses(Message message, String header) throws MessagingException {
		var addresses = switch (header) {
		case "From" -> message.getFrom();
		case "To" -> message.getRecipients(Message.RecipientType.TO);
		default -> message.getRecipients(Message.RecipientType.CC);
		};
		return addresses == null ? List.of()
				: Stream.of(addresses).map(address -> MessageText.decode(address.toString())).toList();
	}
}
