package org.agmas.noellesroles.game.roles.shinjuku.client;

import org.agmas.noellesroles.client.motion.fx.FxBatch;

/** 领域、地标和灯光沿用实体色通道；术式批次额外开启局部材质。 */
final class DomainMesh extends FxBatch {
    DomainMesh() { super(); }
    DomainMesh(double time, boolean low, boolean quiet, int budget) { super(time, low, quiet, budget); }
}
