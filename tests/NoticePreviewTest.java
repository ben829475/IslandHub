package dev.ben.island;

public final class NoticePreviewTest {
    private static int count;
    private static void check(boolean value) {
        if(!value)throw new AssertionError("Notice preview "+count);
        count++;
    }
    public static void main(String[] args) {
        for(int mask=0;mask<32;mask++) {
            check(NoticePreview.show((mask&1)!=0,(mask&2)!=0,(mask&4)!=0,(mask&8)!=0,(mask&16)!=0)
                    ==(mask==19));
        }
        NoticePreview item=new NoticePreview("消息",false,"私密标题","私密正文");
        check(item.title.equals("收到一条新通知") && item.body.isEmpty() && !item.sensitive);
        item=new NoticePreview("消息",true,"周末","下午三点");
        check(item.title.equals("周末") && item.body.equals("下午三点") && item.sensitive);
        item=new NoticePreview("消息",true,"消息","今天");
        check(item.title.isEmpty() && item.body.equals("今天") && item.sensitive);
        item=new NoticePreview("消息",true,"接收成功","接收成功");
        check(item.title.equals("接收成功") && item.body.isEmpty() && item.sensitive);
        item=new NoticePreview(null,true,null,null);
        check(item.app.equals("通知") && item.body.isEmpty() && !item.sensitive);
        check(NoticePreview.horizontal(-42,5,30));
        check(NoticePreview.horizontal(30,2,30));
        check(!NoticePreview.horizontal(29,1,30));
        check(!NoticePreview.horizontal(42,35,30));
        check(!NoticePreview.horizontal(-50,-95,30));
        System.out.println("Notification drop: "+count+" checks passed");
    }
}
