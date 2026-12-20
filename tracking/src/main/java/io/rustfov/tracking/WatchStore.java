package io.rustfov.tracking;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Repository
class WatchStore {
    private final JdbcClient db;

    WatchStore(JdbcClient db) {
        this.db = db;
    }

    List<Long> players() {
        return db.sql("select distinct player_id from watch").query(Long.class).list();
    }

    List<Watch> list(String owner) {
        return db.sql("""
                select w.player_id, p.online, p.checked_at from watch w
                left join presence p using (player_id)
                where w.owner_id = ? order by w.player_id
                """).param(owner).query(Watch.class).list();
    }

    void subscribe(String owner, long id) {
        db.sql("insert into watch values (?, ?) on conflict do nothing").params(owner, id).update();
    }

    @Transactional
    public void unsubscribe(String owner, long id) {
        db.sql("delete from watch where owner_id = ? and player_id = ?").params(owner, id).update();
        db.sql("delete from presence where player_id = ? and not exists (select 1 from watch where player_id = ?)")
                .params(id, id).update();
    }

    /** Первое наблюдение задаёт исходное состояние без уведомления. */
    @Transactional
    public void record(long id, BattleMetrics.Player player) {
        Boolean online = player.presence();
        if (online == null) {
            return;
        }
        db.sql("""
                insert into presence (player_id, online)
                select ?, ? where exists (select 1 from watch where player_id = ?)
                on conflict do nothing
                """).params(id, online, id).update();
        int changed = db.sql("""
                update presence set online = ?, checked_at = now()
                where player_id = ? and online <> ?
                """).params(online, id, online).update();
        if (changed > 0) {
            db.sql("""
                    insert into notification (owner_id, player_id, player_name, online)
                    select owner_id, player_id, ?, ? from watch where player_id = ?
                    """).params(player.name(), online, id).update();
        } else {
            db.sql("update presence set checked_at = now() where player_id = ?").param(id).update();
        }
    }

    List<Notice> inbox(String owner) {
        return db.sql("""
                select id, player_id, player_name, online, observed_at, seen from notification
                where owner_id = ? order by id desc limit 50
                """).param(owner).query(Notice.class).list();
    }

    void markSeen(String owner, long through) {
        db.sql("update notification set seen = true where owner_id = ? and id <= ?").params(owner, through).update();
    }

    record Watch(long playerId, Boolean online, Instant checkedAt) {}
    record Notice(long id, long playerId, String playerName, boolean online, Instant observedAt, boolean seen) {}
}
