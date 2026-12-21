package cn.aca.ultraman.client;

import cn.aca.ultraman.attachment.UltraAttachments;
import cn.aca.ultraman.core.UltraHeroRegistry;
import cn.aca.ultraman.core.UltraHeroSpec;
import cn.aca.ultraman.core.roster.UltraDeviceCatalog;
import cn.aca.ultraman.core.roster.UltraFormGraph;
import cn.aca.ultraman.core.roster.UltraFormNode;
import cn.aca.ultraman.core.roster.UltraFormNodeType;
import cn.aca.ultraman.core.roster.UltraFusionRules;
import cn.aca.ultraman.core.roster.UltraTransformationDeviceSpec;
import cn.aca.ultraman.network.UltraNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * V20 形态图谱轮盘：左侧选择已解锁奥特曼，右侧按 BASE/MODE/ARMOR/BOOST/FUSION/DARK 展示节点与父边。
 * 所有切换仍由服务端校验解锁、能量和冷却；客户端只负责清晰呈现与发起请求。
 */
public class UltraFormWheelScreen extends Screen {
    private static final int PANEL_BG = 0xB8101824;
    private static final int PANEL_BORDER = 0x66516B8C;
    private static final int ROW_H = 22;
    private String selectedHeroId;
    private boolean tooltipsEnabled = true;
    private final List<int[]> connectorDots = new ArrayList<>();
    private final Map<String, int[]> nodeCenters = new LinkedHashMap<>();
    private final Map<String, NodeRect> nodeRects = new LinkedHashMap<>();
    private final Map<String, DenseColumn> denseColumns = new LinkedHashMap<>();

    public UltraFormWheelScreen() {
        super(Component.literal("奥特曼形态图谱"));
    }

    public UltraFormWheelScreen(boolean tooltipsEnabled) {
        this();
        this.tooltipsEnabled = tooltipsEnabled;
    }

    @Override
    protected void init() {
        clearWidgets();
        connectorDots.clear();
        nodeCenters.clear();
        nodeRects.clear();
        denseColumns.clear();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        var state = mc.player.getData(UltraAttachments.PLAYER_STATE);

        List<UltraHeroSpec> available = new ArrayList<>();
        for (UltraHeroSpec spec : UltraHeroRegistry.all()) {
            if (mc.player.isCreative() || state.isUnlocked(spec.id())) {
                available.add(spec);
            }
        }
        if (selectedHeroId == null) {
            selectedHeroId = state.isTransformed() ? state.heroId()
                    : (available.isEmpty() ? "" : available.getFirst().id());
        }
        if (available.stream().noneMatch(h -> h.id().equals(selectedHeroId)) && !available.isEmpty()) {
            selectedHeroId = available.getFirst().id();
        }

        int leftX = 10;
        int leftW = leftPanelWidth();
        int rosterY = 40;
        int buttonGap = 4;
        int buttonW = (leftW - buttonGap) / 2;
        int row = 0;
        for (UltraHeroSpec spec : available) {
            int bx = leftX + 6 + (row % 2) * (buttonW + buttonGap);
            int by = rosterY + (row / 2) * 21;
            boolean active = spec.id().equals(selectedHeroId);
            Button heroButton = Button.builder(
                            Component.literal((active ? "▶ " : "") + shortRosterName(spec)),
                            btn -> {
                                selectedHeroId = spec.id();
                                init();
                            })
                    .bounds(bx, by, buttonW, 18)
                    .build();
            if (tooltipsEnabled) {
                UltraTransformationDeviceSpec heroDevice = UltraDeviceCatalog.forHero(spec.id());
                String deviceInfo = heroDevice == null
                        ? spec.transformerZhName()
                        : heroDevice.zhName() + (heroDevice.hasTriggers() ? " + " + heroDevice.triggerSummary() : "");
                String gestureInfo = heroDevice == null || heroDevice.gestureHint().isBlank()
                        ? ""
                        : "\n起手动作：" + heroDevice.gestureHint();
                heroButton.setTooltip(Tooltip.create(Component.literal(
                        spec.zhName() + " · " + spec.era() + "\n主变身器：" + deviceInfo + gestureInfo)));
            }
            addRenderableWidget(heroButton);
            row++;
        }

        UltraHeroSpec selected = UltraHeroRegistry.get(selectedHeroId);
        if (selected != null) {
            layoutFormNodes(selected, state, mc.player.isCreative(), leftX + leftW + 10, width - 10);
        }

        if (state.isTransformed()) {
            addRenderableWidget(Button.builder(Component.literal("解除变身"), btn -> {
                PacketDistributor.sendToServer(new UltraNetwork.UltraActionPayload(UltraNetwork.ActionType.DETRANSFORM));
                onClose();
            }).bounds(leftX, height - 26, 88, 18).build());
        }
        addRenderableWidget(Button.builder(Component.literal("关闭 [Y]"), btn -> onClose())
                .bounds(width - 82, height - 26, 72, 18).build());
    }

    private void layoutFormNodes(UltraHeroSpec hero, UltraAttachments.UltraPlayerState state,
                                 boolean creative, int graphLeft, int graphRight) {
        List<UltraFormNode> graphNodes = UltraFormGraph.nodes(hero.id());
        if (graphNodes.isEmpty()) return;

        int graphW = Math.max(180, graphRight - graphLeft);
        int centerX = graphLeft + graphW / 2;
        int detailY = height - 82;
        int topLimit = 56;
        int bottomLimit = detailY - 8;
        int centerY = Math.min(158, Math.max(topLimit + 18, (topLimit + bottomLimit) / 2));
        int nodeW = Math.min(108, Math.max(92, graphW / 3));
        int outerW = graphW >= 560 ? Math.min(150, Math.max(108, graphW / 5)) : nodeW;
        int outerH = 18;

        UltraFormNode baseNode = graphNodes.stream()
                .filter(n -> n.type() == UltraFormNodeType.BASE)
                .findFirst()
                .orElse(graphNodes.getFirst());
        UltraHeroSpec.UltraFormSpec baseForm = hero.getForm(baseNode.formId());

        List<UltraFormNode> outerNodes = graphNodes.stream()
                .filter(n -> !n.formId().equals(baseNode.formId()))
                .toList();
        if (outerNodes.size() <= 3) {
            int baseX = centerX - nodeW / 2;
            int baseY = centerY - 9;
            addNodeButton(hero, baseForm, baseNode, state, creative, baseX, baseY, nodeW, 18);
            nodeCenters.put(baseNode.formId(), new int[]{baseX + nodeW / 2, baseY + 9});
            int radiusX = Math.max(54, Math.min(128, (graphW - outerW) / 2 - 7));
            int radiusY = Math.max(20, Math.min(68, Math.min(
                    centerY - topLimit - outerH / 2 - 2,
                    bottomLimit - centerY - outerH / 2 - 2)));
            for (int i = 0; i < outerNodes.size(); i++) {
                UltraFormNode node = outerNodes.get(i);
                double angle = Math.toRadians(-90.0 + i * (360.0 / outerNodes.size()));
                int cx = centerX + (int) Math.round(Math.cos(angle) * radiusX);
                int cy = centerY + (int) Math.round(Math.sin(angle) * radiusY);
                int bx = cx - outerW / 2;
                int by = cy - outerH / 2;
                UltraHeroSpec.UltraFormSpec form = hero.getForm(node.formId());
                addNodeButton(hero, form, node, state, creative, bx, by, outerW, outerH);
                nodeCenters.put(node.formId(), new int[]{cx, cy});
            }
        } else {
            layoutDenseNodes(hero, baseNode, baseForm, outerNodes, state, creative,
                    graphLeft, graphRight, centerX, graphW, detailY);
        }

        if (outerNodes.size() <= 3) {
            for (UltraFormNode node : outerNodes) {
                int[] child = nodeCenters.get(node.formId());
                if (child == null) continue;
                for (String parentId : node.parentIds()) {
                    int[] parent = nodeCenters.get(parentId);
                    if (parent == null) continue;
                    addDottedConnector(parent[0], parent[1], child[0], child[1],
                            withAlpha(node.type().color(), 150));
                }
            }
        }
    }

    private void layoutDenseNodes(UltraHeroSpec hero, UltraFormNode baseNode,
                                  UltraHeroSpec.UltraFormSpec baseForm, List<UltraFormNode> outerNodes,
                                  UltraAttachments.UltraPlayerState state, boolean creative,
                                  int graphLeft, int graphRight, int centerX, int graphW, int detailY) {
        int topLimit = 56;
        int bottomLimit = detailY - 6;
        int availableH = Math.max(48, bottomLimit - topLimit);
        int rows = 1 + (outerNodes.size() + 1) / 2;
        int nodeH = 18;
        while (rows > 2 && rows * nodeH + (rows - 1) * 2 > availableH && nodeH > 14) {
            nodeH--;
        }
        int minGapY = rows > 1 ? 2 : 0;
        int gapY = rows > 1
                ? Math.max(minGapY, Math.min(12, (availableH - rows * nodeH) / (rows - 1)))
                : 0;
        int totalH = rows * nodeH + (rows - 1) * gapY;
        int startY = topLimit + Math.max(0, (availableH - totalH) / 2);

        int gapX = graphW >= 230 ? 14 : 10;
        int denseW = Math.max(70, Math.min(104, (graphW - gapX - 16) / 2));
        int totalW = denseW * 2 + gapX;
        int leftX = centerX - totalW / 2;
        int rightX = leftX + denseW + gapX;

        addDenseNode(hero, baseForm, baseNode, state, creative,
                centerX - denseW / 2, startY, denseW, nodeH, DenseColumn.CENTER);

        for (int i = 0; i < outerNodes.size(); i++) {
            UltraFormNode node = outerNodes.get(i);
            int gridRow = 1 + i / 2;
            boolean centeredLast = i == outerNodes.size() - 1 && i % 2 == 0;
            DenseColumn column = centeredLast ? DenseColumn.CENTER
                    : (i % 2 == 0 ? DenseColumn.LEFT : DenseColumn.RIGHT);
            int x = centeredLast ? centerX - denseW / 2
                    : (column == DenseColumn.LEFT ? leftX : rightX);
            int y = startY + gridRow * (nodeH + gapY);
            UltraHeroSpec.UltraFormSpec form = hero.getForm(node.formId());
            addDenseNode(hero, form, node, state, creative, x, y, denseW, nodeH, column);
        }

        int leftMost = Integer.MAX_VALUE;
        int rightMost = Integer.MIN_VALUE;
        int innerLeft = graphLeft + 6;
        int innerRight = graphRight - 6;
        for (Map.Entry<String, DenseColumn> entry : denseColumns.entrySet()) {
            NodeRect rect = nodeRects.get(entry.getKey());
            if (rect == null) continue;
            if (entry.getValue() == DenseColumn.LEFT) {
                leftMost = Math.min(leftMost, rect.x());
                innerLeft = Math.max(innerLeft, rect.right());
            } else if (entry.getValue() == DenseColumn.RIGHT) {
                rightMost = Math.max(rightMost, rect.right());
                innerRight = Math.min(innerRight, rect.x());
            }
        }
        if (leftMost == Integer.MAX_VALUE) leftMost = centerX - denseW / 2;
        if (rightMost == Integer.MIN_VALUE) rightMost = centerX + denseW / 2;
        int leftRailBase = Math.max(graphLeft + 3, leftMost - 4);
        int rightRailBase = Math.min(graphRight - 3, rightMost + 4);
        int corridorLeft = Math.min(centerX, innerLeft + 2);
        int corridorRight = Math.max(centerX, innerRight - 2);

        int leftLane = 0;
        int rightLane = 0;
        int centerLane = 0;
        for (UltraFormNode node : outerNodes) {
            DenseColumn childColumn = denseColumns.get(node.formId());
            NodeRect childRect = nodeRects.get(node.formId());
            if (childColumn == null || childRect == null) continue;
            for (String parentId : node.parentIds()) {
                DenseColumn parentColumn = denseColumns.get(parentId);
                NodeRect parentRect = nodeRects.get(parentId);
                if (parentColumn == null || parentRect == null) continue;
                List<int[]> path = new ArrayList<>();
                if (parentColumn != DenseColumn.CENTER && childColumn != DenseColumn.CENTER
                        && parentColumn != childColumn) {
                    int lane = centerLane++ % 3;
                    int laneX = corridorLeft + (int) Math.round((corridorRight - corridorLeft) * (lane / 2.0));
                    int parentSide = parentColumn == DenseColumn.LEFT ? parentRect.right() : parentRect.x();
                    int childSide = childColumn == DenseColumn.LEFT ? childRect.right() : childRect.x();
                    path.add(new int[]{parentSide, parentRect.centerY()});
                    path.add(new int[]{laneX, parentRect.centerY()});
                    path.add(new int[]{laneX, childRect.centerY()});
                    path.add(new int[]{childSide, childRect.centerY()});
                } else {
                    DenseColumn anchor = parentColumn == DenseColumn.CENTER ? childColumn : parentColumn;
                    boolean useLeftRail = anchor == DenseColumn.LEFT;
                    int lane = useLeftRail ? leftLane++ % 3 : rightLane++ % 3;
                    int railX = useLeftRail
                            ? Math.max(graphLeft + 2, leftRailBase - lane)
                            : Math.min(graphRight - 2, rightRailBase + lane);
                    int parentSide = useLeftRail ? parentRect.x() : parentRect.right();
                    int childSide = useLeftRail ? childRect.x() : childRect.right();
                    path.add(new int[]{parentSide, parentRect.centerY()});
                    path.add(new int[]{railX, parentRect.centerY()});
                    path.add(new int[]{railX, childRect.centerY()});
                    path.add(new int[]{childSide, childRect.centerY()});
                }
                addDottedPolyline(path, withAlpha(node.type().color(), 170));
            }
        }
    }

    private void addDenseNode(UltraHeroSpec hero, UltraHeroSpec.UltraFormSpec form, UltraFormNode node,
                              UltraAttachments.UltraPlayerState state, boolean creative,
                              int x, int y, int w, int h, DenseColumn column) {
        addNodeButton(hero, form, node, state, creative, x, y, w, h);
        nodeCenters.put(node.formId(), new int[]{x + w / 2, y + h / 2});
        nodeRects.put(node.formId(), new NodeRect(x, y, w, h));
        denseColumns.put(node.formId(), column);
    }

    private void addNodeButton(UltraHeroSpec hero, UltraHeroSpec.UltraFormSpec form, UltraFormNode node,
                               UltraAttachments.UltraPlayerState state, boolean creative,
                               int x, int y, int w, int h) {
        boolean unlocked = creative || state.isFormUnlocked(hero.id(), form);
        boolean current = state.isTransformed() && state.heroId().equals(hero.id()) && state.formId().equals(form.id());
        Font font = Minecraft.getInstance().font;
        String label = fitFormattedWithEllipsis(font, nodeLabel(form, node, unlocked, current), Math.max(24, w - 8));
        Button button = Button.builder(Component.literal(label), b -> {
                    PacketDistributor.sendToServer(new UltraNetwork.SwitchFormPayload(hero.id(), form.id()));
                    onClose();
                })
                .bounds(x, y, w, h)
                .build();

        StringBuilder tip = new StringBuilder();
        tip.append(node.type().zhLabel()).append("形态 · ").append(form.zhName());
        if (current) tip.append("\n当前形态");
        if (!unlocked) {
            tip.append("\n未解锁：").append(form.unlockHint().isBlank() ? "完成对应剧情条件" : form.unlockHint());
        } else {
            tip.append("\n[G] ").append(form.beam().zhName());
            tip.append("\n[C] ").append(form.special().zhName());
            if (node.energyCost() > 0) tip.append("\n切换消耗：").append(node.energyCost()).append(" 光能");
            if (node.cooldownTicks() > 0) {
                tip.append("\n切换冷却：").append(String.format("%.1fs", node.cooldownTicks() / 20.0));
            }
            if (node.timed()) {
                tip.append("\n持续时间：").append(String.format("%.1fs", node.durationTicks() / 20.0));
            }
            if (node.partyRequired()) {
                String resonance = UltraFusionRules.describeResonance(node);
                tip.append("\n共鸣伙伴：").append(resonance.isEmpty() ? "满足合体条件" : resonance);
                tip.append(node.soloBondAllowed() ? "\n单人入口：双角色已解锁并完成前置形态" : "\n必须由附近队友共鸣");
            }
        }
        if (tooltipsEnabled) button.setTooltip(Tooltip.create(Component.literal(tip.toString())));
        addRenderableWidget(button);
    }

    private void addDottedPolyline(List<int[]> points, int color) {
        for (int i = 1; i < points.size(); i++) {
            int[] from = points.get(i - 1);
            int[] to = points.get(i);
            addDottedSegment(from[0], from[1], to[0], to[1], color);
        }
    }

    private void addDottedSegment(int x1, int y1, int x2, int y2, int color) {
        int dx = Integer.signum(x2 - x1);
        int dy = Integer.signum(y2 - y1);
        int steps = Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1));
        for (int i = 2; i < steps - 1; i += 5) {
            connectorDots.add(new int[]{x1 + dx * i, y1 + dy * i, color});
        }
    }

    private void addDottedConnector(int x1, int y1, int x2, int y2, int color) {
        int dx = x2 - x1;
        int dy = y2 - y1;
        int steps = Math.max(Math.abs(dx), Math.abs(dy));
        if (steps <= 0) return;
        for (int i = 4; i < steps - 4; i += 4) {
            double t = i / (double) steps;
            int x = (int) Math.round(x1 + dx * t);
            int y = (int) Math.round(y1 + dy * t);
            connectorDots.add(new int[]{x, y, color});
        }
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        renderBackground(gg, mouseX, mouseY, partialTick);
        int leftX = 10;
        int leftW = leftPanelWidth();
        int graphLeft = leftX + leftW + 10;
        int graphRight = width - 10;
        int panelTop = 24;
        int panelH = height - 54;
        drawPanel(gg, leftX, panelTop, leftW, panelH);
        drawPanel(gg, graphLeft, panelTop, graphRight - graphLeft, panelH);

        gg.drawCenteredString(font, "§b奥特曼形态图谱 §7· V20", width / 2, 6, 0xFFFFFFFF);
        gg.drawString(font, "§6角色名册", leftX + 7, panelTop + 4, 0xFFFFFFFF, false);

        UltraHeroSpec selected = UltraHeroRegistry.get(selectedHeroId);
        if (selected == null) {
            gg.drawCenteredString(font, "§e尚未解锁任何奥特曼，请手持变身器右键或前往星球祭坛传承！",
                    graphLeft + (graphRight - graphLeft) / 2, height / 2, 0xFFFFD86B);
            renderChildren(gg, mouseX, mouseY, partialTick);
            return;
        }

        var state = Minecraft.getInstance().player.getData(UltraAttachments.PLAYER_STATE);
        UltraTransformationDeviceSpec device = UltraDeviceCatalog.forHero(selected.id());
        int headerMaxW = Math.max(80, graphRight - graphLeft - 16);
        String heroMeta = shortRosterName(selected) + " · " + selected.era();
        String formCount = "形态 " + UltraFormGraph.nodes(selected.id()).size();
        String deviceMeta = device == null
                ? "未登记变身器"
                : device.zhName() + " · " + device.family().zhLabel();
        String firstLinePlain = heroMeta + " | " + deviceMeta + " | " + formCount;
        boolean showFormCount = font.width(firstLinePlain) <= headerMaxW;
        if (!showFormCount) {
            firstLinePlain = heroMeta + " | " + deviceMeta;
        }
        if (font.width(firstLinePlain) > headerMaxW) {
            String fixedPrefix = heroMeta + " | ";
            int remaining = Math.max(20, headerMaxW - font.width(fixedPrefix));
            String fittedDevice = fitWithEllipsis(font, deviceMeta, remaining);
            gg.drawString(font, "§b" + shortRosterName(selected) + " §7· " + selected.era()
                    + " §8| §e" + fittedDevice, graphLeft + 8, panelTop + 4, 0xFFFFFFFF, false);
        } else {
            gg.drawString(font, "§b" + shortRosterName(selected) + " §7· " + selected.era()
                    + " §8| §e" + (device == null ? "未登记变身器" : device.zhName()
                    + " §7· " + device.family().zhLabel())
                    + (showFormCount ? " §8| §7形态 " + UltraFormGraph.nodes(selected.id()).size() : ""),
                    graphLeft + 8, panelTop + 4, 0xFFFFFFFF, false);
        }
        String gesture = device == null || device.gestureHint().isBlank() ? "待补充" : device.gestureHint();
        String gesturePrefix = "动作 | ";
        gg.drawString(font, "§8动作 §8| §7", graphLeft + 8, panelTop + 15, 0xFFFFFFFF, false);
        int gestureX = graphLeft + 8 + font.width(gesturePrefix);
        gg.drawString(font, fitWithEllipsis(font, gesture, Math.max(20, headerMaxW - font.width(gesturePrefix))),
                gestureX, panelTop + 15, 0xFFFFFFFF, false);

        for (int[] dot : connectorDots) {
            gg.fill(dot[0], dot[1], dot[0] + 2, dot[1] + 2, dot[2]);
        }

        int detailY = height - 82;
        gg.fill(graphLeft + 6, detailY, graphRight - 6, height - 34, 0x99101824);
        gg.renderOutline(graphLeft + 6, detailY, graphRight - graphLeft - 12, height - 34 - detailY, PANEL_BORDER);
        UltraHeroSpec.UltraFormSpec detailForm = state.isTransformed() && state.heroId().equals(selected.id())
                ? state.activeForm()
                : selected.defaultForm();
        UltraFormNode detailNode = UltraFormGraph.node(selected.id(), detailForm.id());
        String typeName = detailNode == null ? "未知" : detailNode.type().zhLabel();
        gg.drawString(font, "§e当前/默认形态：§f" + detailForm.zhName() + " §8[" + typeName + "]",
                graphLeft + 13, detailY + 4, 0xFFFFFFFF, false);
        gg.drawString(font, "§b[G] §f" + detailForm.beam().zhName(),
                graphLeft + 13, detailY + 15, 0xFFFFFFFF, false);
        gg.drawString(font, "§d[C] §f" + detailForm.special().zhName(),
                graphLeft + 13, detailY + 26, 0xFFFFFFFF, false);
        String status = "§7光能 §b" + state.energy() + "§7/§b" + UltraAttachments.UltraPlayerState.MAX_ENERGY;
        if (state.formSwitchCd() > 0) status += "  §e冷却 " + String.format("%.1fs", state.formSwitchCd() / 20.0);
        if (state.formTicksRemaining() > 0) status += "  §6限时 " + String.format("%.1fs", state.formTicksRemaining() / 20.0);
        gg.drawString(font, status, graphLeft + 13, detailY + 37, 0xFFFFFFFF, false);

        renderChildren(gg, mouseX, mouseY, partialTick);
    }

    private void renderChildren(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        for (var renderable : this.renderables) {
            renderable.render(gg, mouseX, mouseY, partialTick);
        }
    }

    private static void drawPanel(GuiGraphics gg, int x, int y, int w, int h) {
        gg.fill(x, y, x + w, y + h, PANEL_BG);
        gg.renderOutline(x, y, w, h, PANEL_BORDER);
    }

    private int leftPanelWidth() {
        return Math.max(142, Math.min(206, Math.round(width * 0.33f)));
    }

    private static String shortRosterName(UltraHeroSpec spec) {
        String name = spec.zhName();
        if ("初代奥特曼".equals(name)) return "初代";
        if (name.endsWith("奥特曼") && name.length() > 3) {
            return name.substring(0, name.length() - 3).trim();
        }
        return name;
    }

    private static String nodeLabel(UltraHeroSpec.UltraFormSpec form, UltraFormNode node,
                                    boolean unlocked, boolean current) {
        String color = switch (node.type()) {
            case BASE -> "§b";
            case MODE -> "§a";
            case ARMOR -> "§e";
            case BOOST -> "§6";
            case FUSION -> "§d";
            case DARK -> "§c";
        };
        if (!unlocked) {
            return (current ? "§l● " : "§8[锁] ") + "§7[" + node.type().zhLabel() + "] " + form.zhName();
        }
        String prefix = current ? "§l● " : "";
        return prefix + color + "[" + node.type().zhLabel() + "] " + form.zhName();
    }

    private static int withAlpha(int argb, int alpha) {
        return (argb & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    private static String fitWithEllipsis(Font font, String text, int maxWidth) {
        if (font.width(text) <= maxWidth) return text;
        String suffix = "...";
        int suffixWidth = font.width(suffix);
        if (maxWidth <= suffixWidth) return font.plainSubstrByWidth(suffix, maxWidth);
        return font.plainSubstrByWidth(text, maxWidth - suffixWidth) + suffix;
    }

    private static String fitFormattedWithEllipsis(Font font, String text, int maxWidth) {
        if (font.width(text) <= maxWidth) return text;
        String suffix = "...";
        int suffixWidth = font.width(suffix);
        if (maxWidth <= suffixWidth) return font.plainSubstrByWidth(suffix, maxWidth);
        int contentWidth = maxWidth - suffixWidth;
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < text.length(); ) {
            char ch = text.charAt(i);
            if (ch == '\u00a7' && i + 1 < text.length()) {
                out.append(ch).append(text.charAt(i + 1));
                i += 2;
                continue;
            }
            int codePoint = text.codePointAt(i);
            String glyph = new String(Character.toChars(codePoint));
            if (font.width(out.toString() + glyph) > contentWidth) break;
            out.append(glyph);
            i += Character.charCount(codePoint);
        }
        return out.append(suffix).toString();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private enum DenseColumn {
        LEFT,
        RIGHT,
        CENTER
    }

    private record NodeRect(int x, int y, int w, int h) {
        int right() {
            return x + w;
        }

        int centerY() {
            return y + h / 2;
        }
    }
}
