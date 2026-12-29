package de.ibikus.appa.charon.service;

import de.ibikus.appa.charon.dto.ResourceDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

public class PromptParamResolverTest {

    private ResourceService resourceService;
    private PromptParamResolver resolver;

    @BeforeEach
    void setup() {
        resourceService = Mockito.mock(ResourceService.class);
        resolver = new PromptParamResolver(resourceService);
    }

    @Test
    void happyPath_readsUriAndPathAndDoesNotIncludeListByDefault() {
        when(resourceService.readAsText(eq("mcp://fs/foo.txt"))).thenReturn("file-content-foo");
        when(resourceService.readAsText(eq("mcp://fs/bar.txt"))).thenReturn("file-content-bar");

        Map<String, Object> args = Map.of(
                "uri", "mcp://fs/foo.txt",
                "path", "bar.txt"
        );

        Map<String, Object> res = resolver.resolve(args);

        // original keys preserved
        assertEquals("mcp://fs/foo.txt", res.get("uri"));
        assertEquals("bar.txt", res.get("path"));

        // derived keys
        assertEquals("file-content-foo", res.get("resourceText"));
        assertEquals("file-content-bar", res.get("fileContent"));

        // resources not added by default
        assertFalse(res.containsKey("resources"));

        verify(resourceService, times(1)).readAsText("mcp://fs/foo.txt");
        verify(resourceService, times(1)).readAsText("mcp://fs/bar.txt");
        verifyNoMoreInteractions(resourceService);
    }

    @Test
    void readError_isLoggedAndSkipped() {
        when(resourceService.readAsText(eq("mcp://fs/bad.txt"))).thenThrow(new RuntimeException("boom"));

        Map<String, Object> args = Map.of("path", "bad.txt");

        Map<String, Object> res = resolver.resolve(args);

        // fileContent should not be present when read fails
        assertFalse(res.containsKey("fileContent"));
        // original preserved
        assertEquals("bad.txt", res.get("path"));

        verify(resourceService, times(1)).readAsText("mcp://fs/bad.txt");
    }

    @Test
    void includeList_usesListPathOrPathAndReturnsResources() {
        ResourceDto r1 = new ResourceDto();
        r1.setName("a.txt");
        r1.setUri("mcp://fs/a.txt");

        ResourceDto r2 = new ResourceDto();
        r2.setName("subdir");
        r2.setUri("mcp://fs/subdir");

        when(resourceService.listResources(eq("some/path"))).thenReturn(List.of(r1, r2));

        Map<String, Object> args = Map.of(
                "listPath", "some/path",
                "includeList", true
        );

        Map<String, Object> res = resolver.resolve(args);

        assertTrue(res.containsKey("resources"));
        Object resources = res.get("resources");
        assertTrue(resources instanceof List);
        List<?> list = (List<?>) resources;
        assertEquals(2, list.size());
        assertEquals(r1, list.get(0));
        assertEquals(r2, list.get(1));

        verify(resourceService, times(1)).listResources("some/path");
    }
}
