package smartin.miapi.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import imgui.ImGui;
import imgui.flag.ImGuiCol;
import imgui.flag.ImGuiCond;
import imgui.flag.ImGuiInputTextFlags;
import imgui.type.ImBoolean;
import imgui.type.ImString;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import smartin.miapi.Miapi;
import smartin.miapi.editor.registry.RegistryViewer;
import smartin.miapi.editor.syntax.EditorInterface;
import smartin.miapi.modules.properties.util.EditorError;
import smartin.miapi.registries.MiapiRegistry;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.Consumer;

public class JsonEditor implements MiapiEditor {

    private final ImBoolean show = new ImBoolean(true);
    private final ImString content = new ImString(64000);
    private final Consumer<String> onChange;

    private JsonElement currentJson;

    private final Map<ResourceLocation, EditorInterface> interfaces = new HashMap<>();
    private final List<EditorInterface> activeInterfaces = new ArrayList<>();
    private final List<EditorError> currentErrors = new ArrayList<>();

    private static final Map<ResourceLocation, EditorInterface> GLOBAL_INTERFACES = new HashMap<>();

    public static int padding = 2;

    public boolean showErrors = false;

    private boolean readOnly = false;
    private boolean watchFile = true;
    private boolean reloadOnChange = false;

    private Path filePath;

    private WatchService watchService;

    public ResourceLocation resourceLocation;

    public boolean closeOnNoError = false;

    private String lastKnownFileContent;
    private String lastObservedFileContent;

    private boolean externalChangePending = false;

    public JsonEditor(String initialContent, Consumer<String> onChange) {
        this(initialContent, onChange, null, null);
    }

    public JsonEditor(String initialContent, Consumer<String> onChange, Path filePath) {
        this(initialContent, onChange, filePath, null);
    }

    public JsonEditor(String initialContent, Consumer<String> onChange, Path filePath, ResourceLocation resourceLocation) {
        this.content.set(initialContent);
        this.onChange = onChange;
        this.filePath = filePath;
        this.resourceLocation = resourceLocation;

        // Get interfaces through the event system.
        if (resourceLocation != null && filePath != null) {
            List<EditorInterface> eventInterfaces = new ArrayList<>();

            EditorEvents.EDITOR_INTERFACES.invoker().onGetInterfaces(new EditorEvents.EditorInterfaceData(resourceLocation, filePath.toString(), eventInterfaces));

            eventInterfaces.forEach(iface -> {
                interfaces.put(iface.getId(), iface);
                activeInterfaces.add(iface);
            });
        }

        validateContent();
        setupFileWatcher();
    }

    /**
     * Returns the current editor content.
     * This includes unsaved changes.
     */
    public String getContent() {
        return content.get();
    }

    /**
     * Returns the currently parsed JSON.
     */
    public JsonElement getCurrentJson() {
        return currentJson;
    }

    public boolean hasExternalChangePending() {
        return externalChangePending;
    }

    private void setupFileWatcher() {
        if (filePath == null) {
            return;
        }
        try {
            if (Files.exists(filePath)) {
                lastKnownFileContent = Files.readString(filePath);
                lastObservedFileContent = lastKnownFileContent;
            }
            watchService = filePath.getFileSystem().newWatchService();
            Path parent = filePath.toAbsolutePath().getParent();
            if (parent == null) {
                return;
            }
            parent.register(watchService, StandardWatchEventKinds.ENTRY_MODIFY, StandardWatchEventKinds.ENTRY_CREATE, StandardWatchEventKinds.ENTRY_DELETE);
            EditorLogger.getLogger().debug("File watcher setup for: {}", filePath);
        } catch (IOException e) {
            EditorLogger.getLogger().warn("Failed to setup file watcher for: {} - {}", filePath, e.getMessage());
        }
    }

    private void checkFileChanges() {
        if (!watchFile || watchService == null || filePath == null) {
            return;
        }
        WatchKey key = watchService.poll();

        if (key == null) {
            return;
        }

        boolean fileChanged = false;

        for (WatchEvent<?> event : key.pollEvents()) {
            if (event.kind() == StandardWatchEventKinds.OVERFLOW) {
                fileChanged = true;
                continue;
            }

            Object context = event.context();
            if (context instanceof Path changed && filePath.getFileName().equals(changed)) {
                fileChanged = true;
            }
        }
        key.reset();

        if (!fileChanged) {
            return;
        }

        try {
            if (!Files.exists(filePath)) {
                externalChangePending = true;
                return;
            }

            String diskContent = Files.readString(filePath);
            if (diskContent.equals(lastObservedFileContent)) {
                return;
            }
            lastObservedFileContent = diskContent;
            boolean editorHasUnsavedChanges = lastKnownFileContent != null && !content.get().equals(lastKnownFileContent);
            if (editorHasUnsavedChanges) {
                externalChangePending = true;

                EditorLogger.getLogger().warn("File changed externally while local edits are unsaved: {}", filePath);

                return;
            }

            content.set(diskContent);
            lastKnownFileContent = diskContent;
            externalChangePending = false;
            validateContent();
            if (reloadOnChange) {
                onChange.accept(content.get());
            }
        } catch (IOException e) {
            EditorLogger.getLogger().error("Error checking file changes: {}", e.getMessage());
        }
    }

    public void reloadFile() {
        if (filePath == null) {
            return;
        }

        try {
            String newContent = Files.readString(filePath);
            content.set(newContent);
            lastKnownFileContent = newContent;
            lastObservedFileContent = newContent;
            externalChangePending = false;
            validateContent();
        } catch (IOException e) {
            EditorLogger.getLogger().error("Failed to reload file: {} - {}", filePath, e.getMessage());
        }
    }

    public void setReadOnly(boolean readOnly) {
        this.readOnly = readOnly;
    }

    public void setWatchFile(boolean watchFile) {
        this.watchFile = watchFile;
    }

    public void setReloadOnChange(boolean reloadOnChange) {
        this.reloadOnChange = reloadOnChange;
    }

    public static void registerGlobalInterface(EditorInterface editorInterface) {
        GLOBAL_INTERFACES.put(editorInterface.getId(), editorInterface);
    }

    public void addInterface(EditorInterface editorInterface) {
        interfaces.put(editorInterface.getId(), editorInterface);
        activeInterfaces.add(editorInterface);

        validateContent();
    }

    public void removeInterface(ResourceLocation id) {
        EditorInterface removed = interfaces.remove(id);
        if (removed != null) {
            activeInterfaces.remove(removed);
            validateContent();
        }
    }

    private void validateContent() {
        currentErrors.clear();
        try {
            currentJson = JsonParser.parseString(content.get());
            for (EditorInterface iface : activeInterfaces) {
                currentErrors.addAll(iface.validateContent(currentJson, content.get(), 0));
            }

        } catch (Exception e) {
            currentJson = null;
            currentErrors.add(new EditorError(getLineNumber(content.get(), e.getMessage()), e.getMessage(), EditorError.ErrorSeverity.ERROR));
        }
    }

    private int getLineNumber(String content, String errorMessage) {
        if (errorMessage == null) {
            return 1;
        }
        try {
            if (errorMessage.contains("line")) {
                String[] parts = errorMessage.split("line");

                return Integer.parseInt(parts[1].trim().split(" ")[0]);
            }
        } catch (Exception ignored) {
            // Use the fallback line number.
        }
        return 1;
    }


    @Override public void render(GuiGraphics guiGraphics, DeltaTracker deltaTracker) {

        if (!show.get()) {
            close();
            MiapiEditor.editors.remove(this);
            return;
        }

        checkFileChanges();
        boolean hasErrors = !currentErrors.isEmpty();
        String editorId = resourceLocation != null ? resourceLocation.toString() : "editor-" + System.identityHashCode(this);
        ImGui.pushID(editorId);
        ImGui.setNextWindowSize(800, 600, ImGuiCond.FirstUseEver);
        boolean windowVisible = ImGui.begin("JSON Editor " + resourceLocation + "##" + System.identityHashCode(this), show);

        if (windowVisible) {
            float windowWidth = ImGui.getWindowWidth();
            float windowHeight = ImGui.getWindowHeight();
            if (ImGui.button("Save") && currentJson != null && !readOnly) {
                int length = 0;

                while (length < content.getData().length && content.getData()[length] != 0) {
                    length++;
                }

                byte[] truncated = Arrays.copyOf(content.getData(), length);

                String value = new String(truncated, StandardCharsets.UTF_8);
                onChange.accept(value);
            }

            ImGui.sameLine();
            if (ImGui.button("Format") && !readOnly) {
                try {
                    if (currentJson != null) {
                        content.set(Miapi.gson.toJson(currentJson));
                        validateContent();
                    }
                } catch (Exception ignored) {
                }
            }

            if (filePath != null) {
                ImGui.sameLine();
                if (ImGui.button("Reload")) {
                    reloadFile();
                }
                ImGui.sameLine();
                watchFile = ImGui.checkbox("Watch File", watchFile);
                ImGui.sameLine();
                reloadOnChange = ImGui.checkbox("Auto Reload", reloadOnChange);
            }

            if (readOnly) {
                ImGui.sameLine();
                ImGui.textColored(1.0f, 0.7f, 0.0f, 1.0f, "Read Only");
            }
            if (externalChangePending) {
                ImGui.sameLine();
                ImGui.textColored(1.0f, 0.3f, 0.2f, 1.0f, "External Change Detected");
            }

            if (ImGui.button("Registries")) {
                ImGui.openPopup("DropdownMenu" + editorId);
            }
            if (ImGui.beginPopup("DropdownMenu" + editorId)) {
                for (MiapiRegistry<?> registry : MiapiRegistry.REGISTRY_MAP.values()) {
                    if (ImGui.menuItem(registry.getName())) {
                        MiapiEditor.editors.add(new RegistryViewer<>(registry));
                    }
                }
                ImGui.endPopup();
            }

            for (EditorInterface iface : activeInterfaces) {
                Map<String, Runnable> buttons = iface.toolbarButtons();
                for (Map.Entry<String, Runnable> button : buttons.entrySet()) {
                    ImGui.sameLine();

                    if (ImGui.button(button.getKey())) {
                        button.getValue().run();
                    }
                }
            }

            float toolbarHeight = ImGui.getFrameHeightWithSpacing();
            String[] lines = content.get().split("\n", -1);
            float lineHeight = ImGui.getTextLineHeight();
            float desiredHeight = lines.length * lineHeight + ImGui.getStyle().getWindowPaddingY() * 2;
            float contentHeight = windowHeight - toolbarHeight - ImGui.getStyle().getWindowPaddingY() * 8;
            ImGui.separator();
            float gutterWidth = 40;
            float editorWidth = windowWidth - ImGui.getStyle().getWindowPaddingX() * 2;
            float mainEditorWidth = editorWidth - gutterWidth;

            Map<Integer, EditorError> errorsByLine = new HashMap<>();

            for (EditorError error : currentErrors) {

                int line = error.line();

                if (line < 1 || line > lines.length) {
                    line = 1;
                }

                errorsByLine.put(line, error);
            }

            boolean editorContainerVisible = ImGui.beginChild("EditorContainer" + editorId, editorWidth, contentHeight, true);
            if (editorContainerVisible) {
                boolean scrollContainerVisible = ImGui.beginChild("EditorScrollContainer" + editorId, editorWidth, desiredHeight + ImGui.getStyle().getWindowPaddingY() * 2, true);
                if (scrollContainerVisible) {
                    float scrollY = ImGui.getScrollY();
                    boolean gutterVisible = ImGui.beginChild("Gutter" + editorId, gutterWidth, desiredHeight, false);

                    if (gutterVisible) {

                        ImGui.setScrollY(scrollY);
                        float currentY = 0;
                        for (int i = 0; i < lines.length; i++) {
                            ImGui.setCursorPosY(currentY);
                            EditorError error = errorsByLine.get(i + 1);
                            if (error != null) {
                                float[] color = getErrorColor(error.severity());
                                ImGui.pushStyleColor(ImGuiCol.Text, color[0], color[1], color[2], 1.0f);
                                ImGui.text("⚠" + (i + 1));
                                if (ImGui.isItemHovered()) {
                                    ImGui.beginTooltip();
                                    ImGui.pushTextWrapPos(300);
                                    ImGui.textColored(color[0], color[1], color[2], 1.0f, error.message());
                                    ImGui.popTextWrapPos();
                                    ImGui.endTooltip();
                                }
                                ImGui.popStyleColor();
                            } else {
                                ImGui.textDisabled("" + (i + 1));
                            }
                            currentY += lineHeight;
                        }
                    }

                    ImGui.endChild();
                    ImGui.sameLine();
                    boolean mainEditorVisible = ImGui.beginChild("MainEditor" + editorId, mainEditorWidth, desiredHeight, false);
                    if (mainEditorVisible) {
                        ImGui.setScrollY(scrollY);
                        int inputFlags = ImGuiInputTextFlags.AllowTabInput;
                        if (readOnly) {
                            inputFlags |= ImGuiInputTextFlags.ReadOnly;
                        }

                        if (ImGui.inputTextMultiline("##content" + editorId, content, mainEditorWidth - ImGui.getStyle().getWindowPaddingX(), desiredHeight, inputFlags)) {
                            validateContent();
                        }
                    }
                    ImGui.endChild();
                }
                ImGui.endChild();
            }
            ImGui.endChild();
        }
        ImGui.end();

        ImGui.popID();

        if (closeOnNoError && !hasErrors) {
            close();
            MiapiEditor.editors.remove(this);
        }
    }

    private float[] getErrorColor(EditorError.ErrorSeverity severity) {

        return switch (severity) {
            case ERROR -> new float[]{1.0f, 0.0f, 0.0f};
            case WARNING -> new float[]{1.0f, 0.8f, 0.0f};
            case INFO -> new float[]{0.0f, 0.8f, 1.0f};
        };
    }

    @Override public void close() {

        if (watchService != null) {

            try {
                watchService.close();

            } catch (IOException e) {
                EditorLogger.getLogger().warn("Failed to close file watcher: {}", e.getMessage());
            }

            watchService = null;
        }
    }
}