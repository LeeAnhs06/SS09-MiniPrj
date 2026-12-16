package com.pawcare.controller;

import com.pawcare.dto.CompleteStayRequest;
import com.pawcare.dto.CreateStayRequest;
import com.pawcare.dto.RescheduleLogResponse;
import com.pawcare.dto.RescheduleRequest;
import com.pawcare.dto.RescheduleResponse;
import com.pawcare.dto.StayResponse;
import com.pawcare.service.StayService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/stays")
public class StayController {

  private final StayService stayService;

  public StayController(StayService stayService) {
    this.stayService = stayService;
  }

  @GetMapping
  public List<StayResponse> listStays(
      @RequestParam(required = false) String petName,
      @RequestParam(required = false) String status) {
    return stayService.listStays(petName, status);
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public StayResponse createStay(@RequestBody CreateStayRequest request) {
    return stayService.createStay(request);
  }

  @PostMapping("/{stayId}/cancel")
  public StayResponse cancelStay(@PathVariable Long stayId) {
    return stayService.cancelStay(stayId);
  }

  @PostMapping("/{stayId}/reschedule")
  public RescheduleResponse rescheduleStay(@PathVariable Long stayId,
      @RequestBody RescheduleRequest request) {
    return stayService.rescheduleStay(stayId, request);
  }

  @GetMapping("/{stayId}/reschedules")
  public List<RescheduleLogResponse> getRescheduleHistory(@PathVariable Long stayId) {
    return stayService.getRescheduleHistory(stayId);
  }

  @PostMapping("/{stayId}/complete")
  public StayResponse completeStay(@PathVariable Long stayId,
      @RequestBody(required = false) CompleteStayRequest request) {
    return stayService.completeStay(stayId, request);
  }
}
