package com.footballbooking.field;

import com.footballbooking.auth.AuthUser;
import com.footballbooking.field.FieldDtos.FieldRequest;
import com.footballbooking.field.FieldDtos.FieldResponse;
import com.footballbooking.field.FieldDtos.TimeSlot;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/fields")
@RequiredArgsConstructor
public class FieldController {

    private final FieldService fieldService;

    @GetMapping
    public Page<FieldResponse> search(@RequestParam(required = false) String district,
                                      @RequestParam(required = false) FieldType type,
                                      @PageableDefault(size = 10) Pageable pageable) {
        return fieldService.search(district, type, pageable);
    }

    @GetMapping("/mine")
    @PreAuthorize("hasAnyRole('OWNER','ADMIN')")
    public List<FieldResponse> mine(@AuthenticationPrincipal AuthUser user) {
        return fieldService.mine(user);
    }

    @GetMapping("/{id}")
    public FieldResponse get(@PathVariable Long id) {
        return fieldService.get(id);
    }

    @GetMapping("/{id}/availability")
    public List<TimeSlot> availability(@PathVariable Long id,
                                       @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return fieldService.availability(id, date);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER','ADMIN')")
    public FieldResponse create(@Valid @RequestBody FieldRequest request, @AuthenticationPrincipal AuthUser user) {
        return fieldService.create(request, user);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('OWNER','ADMIN')")
    public FieldResponse update(@PathVariable Long id, @Valid @RequestBody FieldRequest request,
                                @AuthenticationPrincipal AuthUser user) {
        return fieldService.update(id, request, user);
    }
}
