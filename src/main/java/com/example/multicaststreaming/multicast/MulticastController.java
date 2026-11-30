package com.example.multicaststreaming.multicast;

import com.example.multicaststreaming.common.ApiResponse;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/multicast")
public class MulticastController {
    private final MulticastGroupRepository groupRepository;

    public MulticastController(MulticastGroupRepository groupRepository) {
        this.groupRepository = groupRepository;
    }

    public record CreateGroupRequest(@NotBlank String groupName) {}

    @PostMapping("/groups")
    public ApiResponse<MulticastGroup> createGroup(@RequestBody CreateGroupRequest req) {
        MulticastGroup g = new MulticastGroup();
        g.setGroupName(req.groupName());
        return ApiResponse.ok(groupRepository.save(g), "Group created");
    }

    @GetMapping("/groups")
    public ApiResponse<List<MulticastGroup>> listGroups() {
        return ApiResponse.ok(groupRepository.findAll());
    }
}

