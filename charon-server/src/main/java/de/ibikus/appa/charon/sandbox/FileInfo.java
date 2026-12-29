package de.ibikus.appa.charon.sandbox;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;

public class FileInfo {
	public String name;
	public boolean directory;
	public long size;
	private String path;
	private String mimeType;

	public static FileInfo fromPath(Path entry) {
		FileInfo info = new FileInfo();
		info.name = entry.getFileName().toString();
		try {
			BasicFileAttributes attrs = Files.readAttributes(entry, BasicFileAttributes.class);
			info.directory = attrs.isDirectory();
			info.size = attrs.size();
		} catch (Exception e) {
			info.directory = false;
			info.size = -1;
		}

		if (!info.directory) {
			info.mimeType = safeProbeContentType(entry);
		} else {
			info.mimeType = "inode/directory"; // можно и null, но так удобнее
		}
		return info;
	}

	private static String safeProbeContentType(Path p) {
		try {
			String mt = Files.probeContentType(p);
			return (mt == null || mt.isBlank()) ? "application/octet-stream" : mt;
		} catch (Exception e) {
			return "application/octet-stream";
		}
	}

	public String getMimeType() {
		return mimeType;
	}

	public String getName() {
		return name;
	}

	public String getPath() {
		return path;
	}

	public void setPath(String path) {
		this.path = path;
	}

	public boolean isDirectory() {
		return directory;
	}

	public long getSize() {
		return size;
	}
}
