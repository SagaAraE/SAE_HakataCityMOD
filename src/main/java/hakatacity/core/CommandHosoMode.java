package hakatacity.core;

import hakatacity.broadcast.server.VoiceServer;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;

import java.util.List;

/**
 * サーバー側のコマンド。サーバー稼働中に「放送できる人」を切り替える。
 *  /hosomod      … 今の設定を表示
 *  /hosomod op   … OPのみ放送できる
 *  /hosomod all  … 全員放送できる
 * 使えるのは OP（権限レベル不問）・シングルプレイのホスト・サーバーのコンソール。
 * 切り替えるとサーバーにいる全員のチャットに知らせ、設定ファイルにも保存する。
 * 放送スピーカーの設定変更は、この設定に関係なく常にOPのみ。
 */
public class CommandHosoMode extends CommandBase {

    @Override
    public String getCommandName() {
        return "hosomod";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/hosomod [op|all]";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0; // 実際の判定は canCommandSenderUseCommand で行う
    }

    @Override
    public boolean canCommandSenderUseCommand(ICommandSender sender) {
        if (sender instanceof MinecraftServer) {
            return true; // サーバーのコンソール
        }
        if (sender instanceof EntityPlayerMP) {
            return BroadcastPermission.isAdmin((EntityPlayerMP) sender);
        }
        return false;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        if (args.length == 0) {
            boolean op = ServerConfig.isOpOnly();
            reply(sender, op ? "sae_hakatacity.msg.modeIsOp" : "sae_hakatacity.msg.modeIsAll",
                    op ? "Broadcast mode: OP only" : "Broadcast mode: everyone");
            return;
        }
        String arg = args[0].toLowerCase();
        boolean opOnly;
        if ("op".equals(arg)) {
            opOnly = true;
        } else if ("all".equals(arg)) {
            opOnly = false;
        } else {
            throw new WrongUsageException(getCommandUsage(sender));
        }
        ServerConfig.setOpOnly(opOnly);

        MinecraftServer server = MinecraftServer.getServer();
        if (server != null) {
            server.getConfigurationManager().sendChatMsg(new ChatComponentTranslation(
                    opOnly ? "sae_hakatacity.msg.modeSetOp" : "sae_hakatacity.msg.modeSetAll"));
            server.addChatMessage(new ChatComponentText(opOnly
                    ? "[HakataCity] Broadcast mode set to OP only" : "[HakataCity] Broadcast mode set to everyone"));
        }
        // 全員に「放送できるか」を送り直し、放送できなくなった人の放送はその場で止める
        PermissionTracker.recheckAll();
        VoiceServer.recheckAll();
    }

    private static void reply(ICommandSender sender, String key, String english) {
        if (sender instanceof EntityPlayerMP) {
            sender.addChatMessage(new ChatComponentTranslation(key));
        } else {
            sender.addChatMessage(new ChatComponentText("[HakataCity] " + english));
        }
    }

    @SuppressWarnings("rawtypes")
    @Override
    public List addTabCompletionOptions(ICommandSender sender, String[] args) {
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args, "op", "all");
        }
        return null;
    }
}
