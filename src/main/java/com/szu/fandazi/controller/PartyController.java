package com.szu.fandazi.controller;

import com.szu.fandazi.common.Result;
import com.szu.fandazi.common.UserContext;
import com.szu.fandazi.dto.PageData;
import com.szu.fandazi.dto.PartyDtos.CancelResult;
import com.szu.fandazi.dto.PartyDtos.CreatePartyRequest;
import com.szu.fandazi.dto.PartyDtos.ExitResult;
import com.szu.fandazi.dto.PartyDtos.JoinRequest;
import com.szu.fandazi.dto.PartyDtos.JoinResult;
import com.szu.fandazi.dto.PartyDtos.PartyDetailView;
import com.szu.fandazi.dto.PartyDtos.PartyOverview;
import com.szu.fandazi.dto.PartyDtos.SelectWindowRequest;
import com.szu.fandazi.dto.PartyDtos.WindowAddRequest;
import com.szu.fandazi.dto.PartyDtos.WindowView;
import com.szu.fandazi.service.PartyService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 饭局与参与：发起、浏览、详情、加入、退出、取消、候选窗口。
 */
@RestController
@RequestMapping("/api/parties")
@RequiredArgsConstructor
public class PartyController {

	private final PartyService partyService;

	/** 发起饭局（成功 201）。 */
	@PostMapping
	public ResponseEntity<Result<PartyDetailView>> create(@Valid @RequestBody CreatePartyRequest request) {
		PartyDetailView data = partyService.create(UserContext.require(), request);
		return ResponseEntity.status(HttpStatus.CREATED).body(Result.ok("发布成功", data));
	}

	/** 浏览和筛选饭局。 */
	@GetMapping
	public Result<PageData<PartyOverview>> list(
			@RequestParam(value = "page", required = false) String page,
			@RequestParam(value = "pageSize", required = false) String pageSize,
			@RequestParam(value = "timeFilter", required = false) String timeFilter,
			@RequestParam(value = "canteenId", required = false) String canteenId,
			@RequestParam(value = "onlyRecruiting", required = false) String onlyRecruiting,
            @RequestParam(value="sort", defaultValue="lifecycle") String sort) {
		return Result.ok(partyService.listParties(page, pageSize, timeFilter, canteenId, onlyRecruiting, sort));
	}

	/** 查看饭局详情。 */
	@GetMapping("/{partyId}")
	public Result<PartyDetailView> detail(@PathVariable("partyId") String partyId) {
		return Result.ok(partyService.detail(UserContext.require(), PartyService.parsePartyId(partyId)));
	}

	/** 加入饭局（成功 201，可选指定候选窗口）。 */
	@PostMapping("/{partyId}/members")
	public ResponseEntity<Result<JoinResult>> join(@PathVariable("partyId") String partyId,
			@RequestBody(required = false) JoinRequest request) {
		JoinResult data = partyService.join(UserContext.require(), PartyService.parsePartyId(partyId), request);
		return ResponseEntity.status(HttpStatus.CREATED).body(Result.ok("加入成功", data));
	}

	/** 退出饭局。 */
	@DeleteMapping("/{partyId}/members/me")
	public Result<ExitResult> exit(@PathVariable("partyId") String partyId) {
		return Result.ok("退出成功", partyService.exit(UserContext.require(), PartyService.parsePartyId(partyId)));
	}

	/** 成员选择自己计划去的窗口。 */
	@PutMapping("/{partyId}/members/me/window")
	public Result<WindowView> selectWindow(@PathVariable("partyId") String partyId,
			@Valid @RequestBody SelectWindowRequest request) {
		return Result.ok(partyService.selectWindow(UserContext.require(), PartyService.parsePartyId(partyId), request.stallId()));
	}

	/** 取消饭局。 */
	@PostMapping("/{partyId}/cancel")
	public Result<CancelResult> cancel(@PathVariable("partyId") String partyId) {
		CancelResult data = partyService.cancel(UserContext.require(), PartyService.parsePartyId(partyId));
		return Result.ok("饭局已取消，成员历史已保留", data);
	}

	/** 查看候选窗口。 */
	@GetMapping("/{partyId}/windows")
	public Result<List<WindowView>> windows(@PathVariable("partyId") String partyId) {
		return Result.ok(partyService.windows(PartyService.parsePartyId(partyId)));
	}

	/** 添加候选窗口（成功 201）。 */
	@PostMapping("/{partyId}/windows")
	public ResponseEntity<Result<WindowView>> addWindow(@PathVariable("partyId") String partyId,
			@Valid @RequestBody WindowAddRequest request) {
		WindowView data = partyService.addWindow(UserContext.require(), PartyService.parsePartyId(partyId), request);
		return ResponseEntity.status(HttpStatus.CREATED).body(Result.ok(data));
	}
}
