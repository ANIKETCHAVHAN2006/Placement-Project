package com.pccoe.placement;

import com.pccoe.placement.model.EmailLog;
import com.pccoe.placement.repo.EmailLogRepository;
import com.pccoe.placement.service.MailBudget;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;

class MailBudgetTest {
    private MailBudget budget(List<EmailLog> existing) throws Exception {
        EmailLogRepository repo = Mockito.mock(EmailLogRepository.class);
        Mockito.when(repo.findBySentAtAfter(any())).thenReturn(existing);
        Mockito.when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
        MailBudget b = new MailBudget(repo, 100);
        var load = MailBudget.class.getDeclaredMethod("load");
        load.setAccessible(true);
        load.invoke(b);
        return b;
    }

    @Test
    void lessImportantMailStopsFirst() throws Exception {
        MailBudget b = budget(new ArrayList<>());
        for (int i = 0; i < 70; i++) assertTrue(b.tryReserve(MailBudget.Kind.NORMAL));
        assertFalse(b.tryReserve(MailBudget.Kind.NORMAL));
        for (int i = 0; i < 15; i++) assertTrue(b.tryReserve(MailBudget.Kind.DIGEST));
        assertFalse(b.tryReserve(MailBudget.Kind.DIGEST));
        for (int i = 0; i < 10; i++) assertTrue(b.tryReserve(MailBudget.Kind.URGENT));
        assertFalse(b.tryReserve(MailBudget.Kind.URGENT));
        assertTrue(b.tryReserve(MailBudget.Kind.CODE));
        assertEquals(96, b.usedLast24h());
    }

    @Test
    void aRestartRemembersTheLast24Hours() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        List<EmailLog> sent = new ArrayList<>(IntStream.range(0, 70).mapToObj(i -> new EmailLog(now.minusHours(2), "NORMAL")).toList());
        sent.add(new EmailLog(now.minusHours(30), "NORMAL"));   // repository already filtered by time in real use
        MailBudget b = budget(sent);
        assertFalse(b.tryReserve(MailBudget.Kind.NORMAL), "70 of 100 already used before the restart");
        assertEquals(70, b.usedLast24h(), "mail older than 24 hours doesn't count");
    }
}
