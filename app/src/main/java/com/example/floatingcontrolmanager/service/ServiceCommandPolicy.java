package com.example.floatingcontrolmanager.service;

import com.example.floatingcontrolmanager.model.RuntimeSnapshot;
import com.example.floatingcontrolmanager.model.ServiceStatus;

/** OSのstartIdとアプリのsessionIdを混同せず、古い要求で現セッションを変更しない。 */
final class ServiceCommandPolicy {
    enum Decision { START, STOP, IGNORE, STOP_IDLE, REJECT_START, FINISH_TERMINATING }

    static Decision decide(boolean start, boolean stop, long requestedId,
                           long ownedId, boolean terminating, RuntimeSnapshot snapshot) {
        if (terminating) return Decision.FINISH_TERMINATING;
        if (ownedId != 0) {
            return stop && requestedId == ownedId && snapshot.sessionId == ownedId
                    && (snapshot.status == ServiceStatus.RUNNING || snapshot.status == ServiceStatus.STOPPING)
                    ? Decision.STOP : Decision.IGNORE;
        }
        if (snapshot.status == ServiceStatus.STARTING) {
            return start && requestedId != 0 && requestedId == snapshot.sessionId
                    ? Decision.START : Decision.IGNORE;
        }
        return start ? Decision.REJECT_START : Decision.STOP_IDLE;
    }
}
