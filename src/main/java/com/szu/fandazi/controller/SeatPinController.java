package com.szu.fandazi.controller;

import com.szu.fandazi.common.Result;
import com.szu.fandazi.common.UserContext;
import com.szu.fandazi.dto.PartyDtos.PinRemovedView;
import com.szu.fandazi.dto.PartyDtos.PinView;
import com.szu.fandazi.dto.PartyDtos.SeatPinRequest;
import com.szu.fandazi.service.PartyService;
import com.szu.fandazi.service.SeatPinService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 座位置顶：发起人从群聊位置卡片里确认当前座位（不改约定集合点）。
 */
@RestController
@RequestMapping("/api/parties/{partyId}/seat-pin")
@RequiredArgsConstructor
public class SeatPinController {

	private final SeatPinService seatPinService;

	/** 置顶指定位置消息（只有发起人）。 */
	@PutMapping
	public Result<PinView> pin(@PathVariable("partyId") String partyId,
			@Valid @RequestBody SeatPinRequest request) {
		return Result.ok(seatPinService.pin(UserContext.require(), PartyService.parsePartyId(partyId), request.messageSeq()));
	}

	/** 取消置顶（只有发起人）。 */
	@DeleteMapping
	public Result<PinRemovedView> unpin(@PathVariable("partyId") String partyId) {
		return Result.ok(seatPinService.unpin(UserContext.require(), PartyService.parsePartyId(partyId)));
	}
}
