package com.loopbase.channel.wechat;

import static org.junit.jupiter.api.Assertions.*;
import com.loopbase.kernel.identity.service.*;
import org.junit.jupiter.api.Test;

class LocalMemberPhoneAuthorizationTest {
    private MemberSettings settings(boolean enabled) {
        var s=new MemberSettings();s.setFakeEnabled(enabled);s.setApplicationId("local-app");return s;
    }
    @Test void defaultAndRealModesCannotUseFakeMaterialOrClaimedPhones() {
        assertEquals(503,assertThrows(MemberAccessException.class,()->new LocalMemberPhoneAuthorization(settings(false),"fake").exchange("l","p")).status());
        assertEquals(503,assertThrows(MemberAccessException.class,()->new LocalMemberPhoneAuthorization(settings(true),"real").exchange("l","p")).status());
        assertEquals("authorization_unavailable",assertThrows(MemberAccessException.class,()->new LocalMemberPhoneAuthorization(settings(true),"real").exchange("l","p")).code());
    }
    @Test void twoControlledMaterialsMustBelongToOneUnusedAttemptAndConfiguredApplication() {
        var p=new LocalMemberPhoneAuthorization(settings(true),"fake");
        p.register(new LocalMemberPhoneAuthorization.Fixture("a","la","pa","wa","13800000001","local-app"));
        p.register(new LocalMemberPhoneAuthorization.Fixture("b","lb","pb","wb","13800000002","local-app"));
        p.register(new LocalMemberPhoneAuthorization.Fixture("bad","lc","pc","wc","13800000003","other-app"));
        for(String[] pair:new String[][]{{"la","pb"},{"not-code","pa"},{"la","not-code"},{"lc","pc"}})
            assertEquals(401,assertThrows(MemberAccessException.class,()->p.exchange(pair[0],pair[1])).status());
        assertEquals("13800000001",p.exchange("la","pa").phone());
        assertEquals(401,assertThrows(MemberAccessException.class,()->p.exchange("la","pa")).status());
        assertEquals("wb",p.exchange("lb","pb").openid());
    }
    @Test void simultaneousProviderCallsConsumeTheControlledPairOnlyOnce() throws Exception {
        var p=new LocalMemberPhoneAuthorization(settings(true),"fake");p.register(new LocalMemberPhoneAuthorization.Fixture("race","l","p","w","13800000004","local-app"));
        var start=new java.util.concurrent.CountDownLatch(1);var calls=new java.util.concurrent.atomic.AtomicInteger();var consumed=new java.util.concurrent.atomic.AtomicInteger();
        var workers=java.util.concurrent.Executors.newFixedThreadPool(2);
        java.util.concurrent.Callable<Boolean> exchange=()->{start.await();calls.incrementAndGet();try{p.exchange("l","p");consumed.incrementAndGet();return true;}catch(MemberAccessException e){assertEquals(401,e.status());return false;}};
        try{var a=workers.submit(exchange);var b=workers.submit(exchange);start.countDown();assertNotEquals(a.get(),b.get());assertEquals(2,calls.get());assertEquals(1,consumed.get());}
        finally{workers.shutdownNow();}
    }
}
