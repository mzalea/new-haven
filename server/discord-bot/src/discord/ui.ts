/**
 * Discord component builders and the custom-IDs that route their interactions.
 */
import {
  ActionRowBuilder,
  ButtonBuilder,
  ButtonStyle,
  EmbedBuilder,
  ModalBuilder,
  TextInputBuilder,
  TextInputStyle,
} from 'discord.js';
import { LINK_PROMPT_TITLE, linkPromptBody } from '../messages.js';

export const CUSTOM_ID = {
  linkButton: 'nh:link:button',
  linkModal: 'nh:link:modal',
  nameField: 'nh:link:name',
} as const;

export function linkPromptEmbed(): EmbedBuilder {
  return new EmbedBuilder()
    .setTitle(LINK_PROMPT_TITLE)
    .setDescription(linkPromptBody())
    .setColor(0x2e86c1);
}

export function linkButtonRow(): ActionRowBuilder<ButtonBuilder> {
  return new ActionRowBuilder<ButtonBuilder>().addComponents(
    new ButtonBuilder()
      .setCustomId(CUSTOM_ID.linkButton)
      .setLabel('Link my Minecraft account')
      .setStyle(ButtonStyle.Primary)
      .setEmoji('🔗'),
  );
}

export function linkModal(): ModalBuilder {
  const nameInput = new TextInputBuilder()
    .setCustomId(CUSTOM_ID.nameField)
    .setLabel('Your Minecraft (Java) username')
    .setStyle(TextInputStyle.Short)
    .setMinLength(3)
    .setMaxLength(16)
    .setRequired(true)
    .setPlaceholder('e.g. SirZalea');

  return new ModalBuilder()
    .setCustomId(CUSTOM_ID.linkModal)
    .setTitle('Link Minecraft account')
    .addComponents(new ActionRowBuilder<TextInputBuilder>().addComponents(nameInput));
}
