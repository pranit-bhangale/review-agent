package com.pranit.agent.api.controller;

import com.pranit.agent.datasource.api.DataSourceService;
import com.pranit.agent.rag.model.UploadLifecycleEvent;
import com.pranit.agent.shared.model.DataSourceDescriptor;
import com.pranit.agent.shared.model.DataSourceId;
import com.pranit.agent.streaming.api.EventSource;
import com.pranit.agent.streaming.api.SseStreamer;
import com.pranit.agent.streaming.model.SseProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;

@Validated
@RestController
@RequestMapping("/api/datasources")
public class DataSourceController {

    private final DataSourceService dataSourceService;
    private final SseStreamer sseStreamer;
    private final SseProperties sseProperties;
    private final ExecutorService virtualExecutor;

    public DataSourceController(
            DataSourceService dataSourceService,
            SseStreamer sseStreamer,
            SseProperties sseProperties,
            @Qualifier("virtualThreadExecutor") ExecutorService virtualExecutor
    ) {
        this.dataSourceService = dataSourceService;
        this.sseStreamer = sseStreamer;
        this.sseProperties = sseProperties;
        this.virtualExecutor = virtualExecutor;
    }

    @PostMapping(value = "/upload", version = "v1", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<DataSourceDescriptor> uploadDocument(
            @RequestPart("file") @NotNull(message = "file is required") MultipartFile file,
            @RequestParam(value = "name", required = false) String name
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(dataSourceService.uploadDocument(file, name));
    }

    @PostMapping(
            value = "/upload/stream",
            version = "v1",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.TEXT_EVENT_STREAM_VALUE
    )
    public SseEmitter uploadDocumentStream(
            @RequestPart("file") @NotNull(message = "file is required") MultipartFile file,
            @RequestParam(value = "name", required = false) String name
    ) {
        String streamId = "upload-" + UUID.randomUUID();
        String fallbackName = file.getOriginalFilename() == null ? "document" : file.getOriginalFilename();
        return sseStreamer.stream(streamId, () -> {
                    EventSource<UploadLifecycleEvent> source = new EventSource<>(sseProperties.queueCapacity());
                    CompletableFuture.runAsync(() -> dataSourceService
                                    .uploadDocumentWithLifecycle(file, name, source::publish), virtualExecutor)
                            .whenComplete((ignored, error) -> {
                                if (error != null) {
                                    Throwable cause = error.getCause() != null ? error.getCause() : error;
                                    source.publish(UploadLifecycleEvent.builder()
                                            .phase(UploadLifecycleEvent.Phase.FAILED)
                                            .name(fallbackName)
                                            .progress(0)
                                            .message(cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage())
                                            .build());
                                }
                                source.finish();
                            });
                    return source;
                },
                event -> SseEmitter.event()
                        .name(event.phase().name().toLowerCase(Locale.ROOT))
                        .data(event)
        );
    }

    @GetMapping(version = "v1")
    public List<DataSourceDescriptor> listAll() {
        return dataSourceService.listAll();
    }

    @GetMapping(value = "/{id}", version = "v1")
    public DataSourceDescriptor get(@PathVariable @NotBlank String id) {
        return dataSourceService.getDescriptor(DataSourceId.builder().value(id).build());
    }

    @DeleteMapping(value = "/{id}", version = "v1")
    public ResponseEntity<Void> remove(@PathVariable @NotBlank String id) {
        dataSourceService.remove(DataSourceId.builder().value(id).build());
        return ResponseEntity.noContent().build();
    }
}
