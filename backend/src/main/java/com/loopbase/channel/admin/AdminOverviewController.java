package com.loopbase.channel.admin;

import com.loopbase.kernel.identity.service.AdminOverviewService;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
public class AdminOverviewController {
    private final AdminOverviewService overview;
    public AdminOverviewController(AdminOverviewService overview) { this.overview=overview; }
    @GetMapping("/api/admin/overview")
    public Map<String,Object> overview() { return overview.overview(); }
}
