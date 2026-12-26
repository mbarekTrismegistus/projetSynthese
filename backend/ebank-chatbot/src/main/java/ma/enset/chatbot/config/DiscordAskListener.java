package ma.enset.chatbot.config;

import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.Set;

import ma.enset.chatbot.agent.EBankAgent;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;

public class DiscordAskListener extends ListenerAdapter {

    private static final Logger LOG = Logger.getLogger(DiscordAskListener.class.getName());
    private final EBankAgent agent;
    private final Set<String> allowedUserIds;

    public DiscordAskListener(EBankAgent agent, Set<String> allowedUserIds) {
        this.agent = agent;
        this.allowedUserIds = allowedUserIds;
    }

    @Override
    public void onSlashCommandInteraction(SlashCommandInteractionEvent event) {
        if (!event.getName().equals("ask")) {
            return;
        }
        if (!allowedUserIds.contains(event.getUser().getId())) {
            event.reply("This account is not allowed to use the eBank counselor assistant.").setEphemeral(true).queue();
            return;
        }
        String query = event.getOption("query").getAsString();
        event.deferReply().queue(hook -> {
            try {
                hook.editOriginal(agent.chat(query)).queue();
            } catch (RuntimeException error) {
                LOG.log(Level.WARNING, "Discord message could not be handled", error);
                hook.editOriginal("The assistant could not process that request.").queue();
            }
        });
    }
}
