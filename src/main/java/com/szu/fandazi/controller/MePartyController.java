package com.szu.fandazi.controller;

import com.szu.fandazi.common.Result;
import com.szu.fandazi.common.UserContext;
import com.szu.fandazi.dto.ChatDtos.ChatSessionItem;
import com.szu.fandazi.dto.PageData;
import com.szu.fandazi.dto.PartyDtos.MyCreatedItem;
import com.szu.fandazi.dto.PartyDtos.MyJoinedItem;
import com.szu.fandazi.service.MessageService;
import com.szu.fandazi.service.PartyService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 我的饭局与我的会话（未读数）。
 */
@RestController
@RequestMapping("/api/me")
@RequiredArgsConstructor
public class MePartyController {

	private final PartyService partyService;
	private final MessageService messageService;

	/** 我发起的饭局。 */
	@GetMapping("/parties/created")
	public Result<PageData<MyCreatedItem>> created(
			@RequestParam(value = "page", required = false) String page,
			@RequestParam(value = "pageSize", required = false) String pageSize) {
		return Result.ok(partyService.myCreated(UserContext.require(), page, pageSize));
	}

	/** 我加入的饭局（默认包含参加历史）。 */
	@GetMapping("/parties/joined")
	public Result<PageData<MyJoinedItem>> joined(
			@RequestParam(value = "page", required = false) String page,
			@RequestParam(value = "pageSize", required = false) String pageSize,
			@RequestParam(value = "includeHistory", required = false) String includeHistory) {
		return Result.ok(partyService.myJoined(UserContext.require(), page, pageSize, includeHistory));
	}

	/** 我的饭局会话与未读数。 */
	@GetMapping("/chat-sessions")
	public Result<PageData<ChatSessionItem>> chatSessions(
			@RequestParam(value = "page", required = false) String page,
			@RequestParam(value = "pageSize", required = false) String pageSize) {
		return Result.ok(messageService.sessions(UserContext.require(), page, pageSize));
	}
}
