package com.loopbase.channel.clinic;

import com.fasterxml.jackson.databind.JsonNode;
import com.loopbase.channel.shared.AuthTokenFilter;
import com.loopbase.kernel.memory.PatientException;
import com.loopbase.kernel.memory.PatientService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/clinic/patients")
public class ClinicPatientController {
    private final PatientService patients;
    public ClinicPatientController(PatientService patients) { this.patients = patients; }

    private PatientService.Context context(HttpServletRequest request) {
        if (!"TENANT".equals(request.getAttribute(AuthTokenFilter.ATTR_KIND))) throw new PatientException(403, "请先进入诊所工作台");
        return new PatientService.Context((Long) request.getAttribute(AuthTokenFilter.ATTR_SESSION_ID),
                (Long) request.getAttribute(AuthTokenFilter.ATTR_IDENTITY_ID),
                (Long) request.getAttribute(AuthTokenFilter.ATTR_TENANT_ID));
    }
    @GetMapping
    public JsonNode search(HttpServletRequest r, @RequestParam(defaultValue = "") String query) { return patients.search(context(r), query); }
    @GetMapping("/{id}")
    public JsonNode get(HttpServletRequest r, @PathVariable long id) { return patients.get(context(r), id); }
    @GetMapping("/{id}/history")
    public JsonNode history(HttpServletRequest r, @PathVariable long id) { return patients.history(context(r), id); }
    @PostMapping
    public JsonNode create(HttpServletRequest r, @RequestBody JsonNode form) { return patients.create(context(r), form); }
    @PutMapping("/{id}/referrer")
    public JsonNode referrer(HttpServletRequest r, @PathVariable long id, @RequestBody JsonNode form) { return patients.update(context(r), id, "REFERRAL", form); }
    @PutMapping("/{id}/contact")
    public JsonNode contact(HttpServletRequest r, @PathVariable long id, @RequestBody JsonNode form) { return patients.update(context(r), id, "CONTACT", form); }
    @PostMapping("/{id}/contact-process")
    public JsonNode process(HttpServletRequest r,@PathVariable String id,@RequestBody JsonNode form){
        if(!r.getParameterMap().isEmpty()||!id.matches("[1-9][0-9]{0,18}"))throw new PatientException(400,"请核对客户编号或查询条件");
        try{return patients.update(context(r),Long.parseLong(id),"CONTACT_PROCESS",form);}catch(NumberFormatException e){throw new PatientException(400,"请核对客户编号");}
    }
    @PostMapping("/operation-recovery")
    public JsonNode recovery(HttpServletRequest r,@RequestBody JsonNode form){if(!r.getParameterMap().isEmpty())throw new PatientException(400,"请核对查询条件");return patients.recover(context(r),form);}
    @ExceptionHandler(PatientException.class)
    public ResponseEntity<?> rejected(PatientException e) {
        var body = new LinkedHashMap<String, Object>();
        body.put("error", "patient_rejected"); body.put("message", e.getMessage());
        if (e.patientId() != null) body.put("patientId", Long.toString(e.patientId()));
        return ResponseEntity.status(e.status()).body(body);
    }
}
