package com.pccoe.placement.web;

import com.pccoe.placement.model.DataImport;
import com.pccoe.placement.service.DataImportService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Admin: import the student list and past placements from Excel/CSV (rows read in the browser), and undo imports. */
@RestController
@RequestMapping("/api/admin/data-import")
public class DataImportController {
    private final DataImportService service;

    public DataImportController(DataImportService service) { this.service = service; }

    @PostMapping("/students")
    public Map<String, Object> students(@RequestBody DataImportService.Request req) { return service.importStudents(req); }

    @PostMapping("/placements")
    public Map<String, Object> placements(@RequestBody DataImportService.Request req) { return service.importPlacements(req); }

    @GetMapping("/history")
    public List<DataImport> history() { return service.history(); }

    @PostMapping("/{id}/undo")
    public Map<String, Object> undo(@PathVariable Long id) { return service.undo(id); }
}
