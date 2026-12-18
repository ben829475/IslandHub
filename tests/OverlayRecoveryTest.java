package dev.ben.island;

public final class OverlayRecoveryTest {
    private static int checks;
    private static void check(boolean ok) {
        if(!ok)throw new AssertionError("overlay recovery "+(checks+1));
        checks++;
    }
    public static void main(String[] args) {
        OverlayRecovery retry=new OverlayRecovery(300,1200,5000);
        check(!retry.waiting());
        retry.success(0);
        check(retry.failed(5)==300);
        for(int i=0;i<20;i++) {
            check(retry.waiting());
            check(retry.failed(i+10)==-1);
        }
        retry.beginAttempt();
        check(!retry.waiting());
        retry.success(305);
        check(retry.failed(330)==1200);
        retry.beginAttempt();
        check(retry.failed(1530)==5000);
        retry.beginAttempt();
        check(retry.failed(6530)==-1 && retry.waiting());
        retry.reset();
        check(!retry.waiting());
        check(retry.failed(7000)==300);
        retry.beginAttempt();
        retry.success(7300);
        retry.success(27000);
        check(retry.failed(27300)==300);
        retry.reset();
        check(!retry.waiting());
        System.out.println("Overlay recovery: "+checks+" checks passed");
    }
}
