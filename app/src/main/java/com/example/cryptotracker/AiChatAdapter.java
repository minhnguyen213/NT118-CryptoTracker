package com.example.cryptotracker;

import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

public class AiChatAdapter extends RecyclerView.Adapter<AiChatAdapter.ChatViewHolder> {

    public static class ChatMessage {
        public final boolean isUser;
        public final String text;

        public ChatMessage(boolean isUser, String text) {
            this.isUser = isUser;
            this.text = text;
        }
    }

    private final List<ChatMessage> messages;

    public AiChatAdapter(List<ChatMessage> messages) {
        this.messages = messages;
    }

    @NonNull
    @Override
    public ChatViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_ai_message, parent, false);
        return new ChatViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ChatViewHolder holder, int position) {
        ChatMessage msg = messages.get(position);
        holder.tvBody.setText(msg.text);

        if (msg.isUser) {
            holder.layoutRoot.setGravity(Gravity.END);
            holder.layoutBubble.setBackgroundResource(R.drawable.bg_btn_primary);
            holder.tvSender.setText("Bạn");
            holder.tvSender.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), R.color.cg_bg_chip));
            holder.tvBody.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), R.color.white));
        } else {
            holder.layoutRoot.setGravity(Gravity.START);
            holder.layoutBubble.setBackgroundResource(R.drawable.bg_card_flat);
            holder.tvSender.setText("Trợ lý AI");
            holder.tvSender.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), R.color.cg_text_secondary));
            holder.tvBody.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), R.color.cg_text_primary));
        }
    }

    @Override
    public int getItemCount() {
        return messages.size();
    }

    static class ChatViewHolder extends RecyclerView.ViewHolder {
        LinearLayout layoutRoot, layoutBubble;
        TextView tvSender, tvBody;

        ChatViewHolder(@NonNull View itemView) {
            super(itemView);
            layoutRoot = itemView.findViewById(R.id.layoutMessageRoot);
            layoutBubble = itemView.findViewById(R.id.layoutBubble);
            tvSender = itemView.findViewById(R.id.tvMessageSender);
            tvBody = itemView.findViewById(R.id.tvMessageBody);
        }
    }
}
