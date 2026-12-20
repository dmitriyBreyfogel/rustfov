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

    boolean wasPlaying(long id) {
        return db.sql("select online from presence where player_id = ?").param(id)
                .query(Boolean.class).optional().orElse(true);
    }

    void unavailable(long id) {
        db.sql("update presence set available = false where player_id = ?").param(id).update();
    }

    List<Long> players() {
        return db.sql("select distinct player_id from watch").query(Long.class).list();
    }

    List<Watch> list(String owner) {
        return db.sql("""
                select w.player_id::text as player_id, p.player_name,
                    case when p.available and p.checked_at > now() - interval '5 minutes' then p.online end as online,
                    p.checked_at from watch w
                left join presence p using (player_id)
                where w.owner_id = ? order by w.player_id
                """).param(owner).query(Watch.class).list();
    }

    @Transactional
    public void subscribe(String owner, long id) {
        db.sql("select pg_advisory_xact_lock(cast(? as bigint))").param(owner).query((rs, row) -> true).single();
        if (list(owner).size() >= 30) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.CONFLICT);
        }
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
    public void record(long id, SteamPresence.Player player) {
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
                update presence set online = ?, checked_at = now(), available = true, player_name = ?
                where player_id = ? and online <> ?
                """).params(online, player.name(), id, online).update();
        if (changed > 0) {
            db.sql("""
                    insert into notification (owner_id, player_id, player_name, online)
                    select owner_id, player_id, ?, ? from watch where player_id = ?
                    """).params(player.name(), online, id).update();
        } else {
            db.sql("update presence set checked_at = now(), available = true, player_name = ? where player_id = ?")
                    .params(player.name(), id).update();
        }
    }

    List<Notice> inbox(String owner) {
        return db.sql("""
                select id, player_id::text as player_id, player_name, online, observed_at, seen from notification
                where owner_id = ? order by id desc limit 50
                """).param(owner).query(Notice.class).list();
    }

    void markSeen(String owner, long through) {
        db.sql("update notification set seen = true where owner_id = ? and id <= ?").params(owner, through).update();
    }

    record Watch(String playerId, String playerName, Boolean online, Instant checkedAt) {}
    record Notice(long id, String playerId, String playerName, boolean online, Instant observedAt, boolean seen) {}
}
