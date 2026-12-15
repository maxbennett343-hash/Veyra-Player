package com.veyra.nova;
import java.util.*;
/** Main-thread queue model with stable selection and non-destructive snapshots. */
final class QueueModel<T> {
    private final List<T> items=new ArrayList<>();
    private int index=-1,priorityNext=0;
    synchronized void replace(List<T> list,int selected){items.clear();items.addAll(list);priorityNext=0;index=items.isEmpty()?-1:Math.max(0,Math.min(selected,items.size()-1));}
    synchronized T current(){return index<0?null:items.get(index);}
    synchronized int selected(){return index;}
    synchronized List<T> snapshot(){return new ArrayList<>(items);}
    synchronized T select(int n){if(n<0||n>=items.size())return null;priorityNext=0;index=n;return items.get(n);}
    synchronized boolean insert(T item,boolean next){if(item==null)return false;if(items.isEmpty()){items.add(item);index=0;return true;}int at=next?index+1:items.size();items.add(at,item);if(next)priorityNext++;return true;}
    synchronized boolean move(int from,int to){
        if(from<0||to<0||from>=items.size()||to>=items.size()||from==to)return false;
        T item=items.remove(from);items.add(to,item);
        if(index==from)index=to;
        else if(from<index&&to>=index)index--;
        else if(from>index&&to<=index)index++;
        priorityNext=0;return true;
    }
    synchronized boolean remove(int at){
        if(at<0||at>=items.size()||at==index)return false;
        items.remove(at);if(at<index)index--;priorityNext=0;return true;
    }
    synchronized T shift(int offset,boolean automatic,int repeat,boolean shuffle,Random rng){
        if(items.isEmpty())return null;
        if(automatic&&repeat==2)return current();
        if(offset>0&&priorityNext>0&&index+1<items.size()){index++;priorityNext--;return current();}
        if(shuffle&&items.size()>1){int n=rng.nextInt(items.size()-1);if(n>=index)n++;return select(n);}
        int n=index+offset;
        if(n>=items.size()&&automatic&&repeat==0)return null;
        return select(Math.floorMod(n,items.size()));
    }
}
