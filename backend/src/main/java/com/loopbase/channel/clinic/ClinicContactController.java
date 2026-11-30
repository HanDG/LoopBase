package com.loopbase.channel.clinic;

import com.fasterxml.jackson.databind.JsonNode;
import com.loopbase.channel.shared.AuthTokenFilter;
import com.loopbase.kernel.memory.*;
import com.loopbase.kernel.ledger.PointService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class ClinicContactController {
    private final ContactService contacts;
    public ClinicContactController(ContactService contacts){this.contacts=contacts;}
    private long source(HttpServletRequest r){return (Long)r.getAttribute(AuthTokenFilter.ATTR_SESSION_ID);}
    @GetMapping("/api/clinic/contacts") public JsonNode search(HttpServletRequest r,@RequestParam(defaultValue="") String query){return contacts.search(source(r),query);}
    @GetMapping("/api/clinic/patients/{patient}/contacts") public JsonNode list(HttpServletRequest r,@PathVariable long patient){return contacts.list(source(r),patient);}
    @PostMapping("/api/clinic/patients/{patient}/contacts") public JsonNode attach(HttpServletRequest r,@PathVariable long patient,@RequestBody JsonNode f){return contacts.attach(source(r),patient,f);}
    @PutMapping("/api/clinic/contacts/{contact}") public JsonNode edit(HttpServletRequest r,@PathVariable long contact,@RequestBody JsonNode f){return contacts.edit(source(r),contact,f);}
    @PostMapping("/api/clinic/patients/{patient}/contacts/{contact}/unlink") public JsonNode unlink(HttpServletRequest r,@PathVariable long patient,@PathVariable long contact,@RequestBody JsonNode f){return contacts.unlink(source(r),patient,contact,f);}
    @ExceptionHandler(PatientException.class) public ResponseEntity<?> rejected(PatientException e){return ResponseEntity.status(e.status()).body(Map.of("error","contact_rejected","message",e.getMessage()));}
    @ExceptionHandler(PointService.Rejected.class) public ResponseEntity<?> rejected(PointService.Rejected e){return ResponseEntity.status(e.status()).body(Map.of("error","contact_rejected","message",e.getMessage()));}
}
