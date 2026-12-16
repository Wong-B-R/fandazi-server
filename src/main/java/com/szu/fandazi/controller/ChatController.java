package com.szu.fandazi.controller;

import com.szu.fandazi.common.Result;
import com.szu.fandazi.common.UserContext;
import com.szu.fandazi.dto.ChatDtos.MessagePage;
import com.szu.fandazi.dto.ChatDtos.ReadStateRequest;
import com.szu.fandazi.dto.ChatDtos.ReadStateView;
import com.szu.fandazi.dto.ChatDtos.SendMessageRequest;
import com.szu.fandazi.dto.ChatDtos.SendReceipt;
import com.szu.fandazi.service.MessageService;
import com.szu.fandazi.service.PartyService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 快捷群聊接口：消息列表、发送、发送回执、已读确认。
 */
@RestController
@RequestMapping("/api/parties/{partyId}/messages")
@RequiredArgsConstructor
public class ChatController {

	private final MessageService messageService;

	/** 读取本局消息页（beforeSeq / afterSeq 互斥；不传取最近一页）。 */
	@GetMapping
	public Result<MessagePage> list(@PathVariable("partyId") String partyId,
			@RequestParam(value = "beforeSeq", required = false) String beforeSeq,
			@RequestParam(value = "afterSeq", required = false) String afterSeq,
			@RequestParam(value = "limit", required = false) String limit) {
		return Result.ok(messageService.list(UserContext.require(), PartyService.parsePartyId(partyId), beforeSeq, afterSeq, limit));
	}

	/** 发送消息（新建 201；同号同摘要重放 200）。 */
	@PostMapping
	public ResponseEntity<Result<SendReceipt>> send(@PathVariable("partyId") String partyId,
			@Valid @RequestBody SendMessageRequest request) {
		MessageService.SendOutcome outcome = messageService.send(UserContext.require(), PartyService.parsePartyId(partyId), request);
		HttpStatus status = outcome.created() ? HttpStatus.CREATED : HttpStatus.OK;
		return ResponseEntity.status(status).body(Result.ok(outcome.receipt()));
	}

	/** 查询本人某条客户端消息号的发送回执（退出后仍可查）。 */
	@GetMapping("/requests/{clientMsgId}")
	public Result<SendReceipt> receipt(@PathVariable("partyId") String partyId,
			@PathVariable("clientMsgId") String clientMsgId) {
		return Result.ok(messageService.receipt(UserContext.require(), PartyService.parsePartyId(partyId), clientMsgId));
	}

	/** 确认已读（游标单调前进，不超过本局末序号）。 */
	@PutMapping("/read-state")
	public Result<ReadStateView> readState(@PathVariable("partyId") String partyId,
			@Valid @RequestBody ReadStateRequest request) {
		return Result.ok(messageService.readState(UserContext.require(), PartyService.parsePartyId(partyId), request));
	}
}
