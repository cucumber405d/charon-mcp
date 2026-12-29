package de.ibikus.mcpserver.sandbox;

import java.io.IOException;
import java.util.List;

public interface SandboxService {

    String readFile(String relativePath) throws IOException;

    void writeFile(String relativePath, String content) throws IOException;

    void createFile(String relativePath, String content) throws IOException;

    void deleteFile(String relativePath) throws IOException;

    List<FileInfo> listFiles(String relativePath) throws IOException;
}

