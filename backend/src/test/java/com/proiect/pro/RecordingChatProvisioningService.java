package com.proiect.pro;

import com.proiect.common.ChatProvisioningService;
import com.proiect.common.LensType;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Test-scoped CDI {@link Alternative} that records {@link ChatProvisioningService} calls.
 * Returns {@link Optional#empty()} by default (preserving stub contract assertions in other tests)
 * and returns a configured conversationId when enabled by {@link ProResourceTest}.
 */
@Alternative
@Priority(1)
@ApplicationScoped
public class RecordingChatProvisioningService implements ChatProvisioningService {

    public record DirectChatCall(LensType lens, Long userAId, Long userBId, String initialMessage) {
    }

    public record GroupChatCall(LensType lens, Long creatorId, String name, String description, List<Long> memberIds) {
    }

    private final List<DirectChatCall> directChatCalls = new CopyOnWriteArrayList<>();
    private final List<GroupChatCall> groupChatCalls = new CopyOnWriteArrayList<>();
    private volatile Long nextDirectChatId = null;
    private volatile Long nextGroupChatId = null;

    public void reset() {
        directChatCalls.clear();
        groupChatCalls.clear();
        nextDirectChatId = null;
        nextGroupChatId = null;
    }

    public void setNextDirectChatId(Long id) {
        this.nextDirectChatId = id;
    }

    public void setNextGroupChatId(Long id) {
        this.nextGroupChatId = id;
    }

    public List<DirectChatCall> getDirectChatCalls() {
        return new ArrayList<>(directChatCalls);
    }

    public List<GroupChatCall> getGroupChatCalls() {
        return new ArrayList<>(groupChatCalls);
    }

    @Override
    public Optional<Long> ensureDirectChat(LensType lens, Long userAId, Long userBId, String initialMessage) {
        directChatCalls.add(new DirectChatCall(lens, userAId, userBId, initialMessage));
        return Optional.ofNullable(nextDirectChatId);
    }

    @Override
    public Optional<Long> createGroupChat(LensType lens, Long creatorId, String name, String description, List<Long> memberIds) {
        groupChatCalls.add(new GroupChatCall(lens, creatorId, name, description, memberIds));
        return Optional.ofNullable(nextGroupChatId);
    }

    @Override
    public void addParticipant(Long conversationId, Long userId) {
    }

    @Override
    public void removeParticipant(Long conversationId, Long userId) {
    }
}
