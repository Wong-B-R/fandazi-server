package com.szu.fandazi.controller;

import com.szu.fandazi.common.Result;
import com.szu.fandazi.common.UserContext;
import com.szu.fandazi.dto.PartyDtos.ReminderRequest;
import com.szu.fandazi.dto.PartyDtos.ReminderView;
import com.szu.fandazi.service.PartyService;
import com.szu.fandazi.service.ReminderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 站内开饭提醒（不做微信订阅）。
 */
@RestController
@RequestMapping("/api/parties/{partyId}")
@RequiredArgsConstructor
public class ReminderController {

	private final ReminderService reminderService;

	/** 设置本人开饭提醒（0 / 10 / 30 分钟）。 */
	@PutMapping("/reminder")
	public Result<ReminderView> setReminder(@PathVariable("partyId") String partyId,
			@Valid @RequestBody ReminderRequest request) {
		return Result.ok(reminderService.setReminder(UserContext.require(), PartyService.parsePartyId(partyId), request.minutes()));
	}

	/** 查看本人开饭提醒状态。 */
	@GetMapping("/meal-reminder")
	public Result<ReminderView> getReminder(@PathVariable("partyId") String partyId) {
		return Result.ok(reminderService.getReminder(UserContext.require(), PartyService.parsePartyId(partyId)));
	}
}
