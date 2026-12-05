package com.fixforward.quotation.api;
import com.fixforward.quotation.domain.*; import com.fixforward.quotation.service.*; import jakarta.validation.Valid; import org.springframework.http.*; import org.springframework.web.bind.annotation.*; import java.util.*;
@RestController @RequestMapping("/api/v1/quotations") public class QuotationController { private final QuotationService service; public QuotationController(QuotationService s){service=s;}
 @PostMapping public ResponseEntity<QuotationResponses.Detail> create(@Valid @RequestBody QuotationRequests.Create r){return ResponseEntity.status(HttpStatus.CREATED).body(service.create(r));}
 @GetMapping("/{id}") public QuotationResponses.Detail get(@PathVariable UUID id){return service.get(id);}
 @GetMapping(params="repairRequestId") public List<QuotationResponses.Detail> forRequest(@RequestParam UUID repairRequestId){return service.forRequest(repairRequestId);}
 @PatchMapping("/{id}/status") public QuotationResponses.Detail status(@PathVariable UUID id,@Valid @RequestBody QuotationRequests.Status r){return service.status(id,r.status());}
 @PostMapping("/{id}/analysis") public QuotationResponses.Detail analysis(@PathVariable UUID id){return service.analysis(id);}
 @PostMapping("/{id}/accept") public QuotationResponses.Detail accept(@PathVariable UUID id){return service.status(id,QuotationStatus.ACCEPTED);}
}
