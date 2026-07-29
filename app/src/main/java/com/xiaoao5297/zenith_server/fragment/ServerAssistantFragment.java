package com.xiaoao5297.zenith_server.fragment;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.fragment.app.Fragment;

import com.xiaoao5297.zenith_server.R;

import com.xiaoao5297.zenith_server.activity.BackupActivity;
import com.xiaoao5297.zenith_server.activity.FileBrowserActivity;
import com.xiaoao5297.zenith_server.activity.FrpActivity;

public class ServerAssistantFragment extends Fragment
{
	@Override
	public View onCreateView(LayoutInflater inflater,ViewGroup container,Bundle savedInstanceState)
	{
		LinearLayout layout=new LinearLayout(getActivity());
		layout.setOrientation(LinearLayout.VERTICAL);
		layout.setBackgroundColor(0xFF1B1B1F);
		layout.setPadding(30,30,30,30);

		TextView title=new TextView(getActivity());
		title.setText(R.string.server_assistant);
		title.setTextColor(0xFFFFFFFF);
		title.setTextSize(20);
		title.setPadding(0,0,0,30);
		layout.addView(title);

		layout.addView(createEntry(getString(R.string.frp),getString(R.string.frp_description),R.drawable.ic_dns,v->{
			startActivity(new Intent(getActivity(),FrpActivity.class));
		}));
		layout.addView(createEntry(getString(R.string.auto_backup),getString(R.string.backup_description),R.drawable.ic_storage,v->{
			startActivity(new Intent(getActivity(),BackupActivity.class));
		}));
		layout.addView(createEntry(getString(R.string.file_manager),getString(R.string.file_manager_description),R.drawable.ic_folder,v->{
			startActivity(new Intent(getActivity(),FileBrowserActivity.class));
		}));

		return layout;
	}

	private View createEntry(String title,String subtitle,int iconRes,View.OnClickListener onClick)
	{
		LinearLayout card=new LinearLayout(getActivity());
		card.setOrientation(LinearLayout.HORIZONTAL);
		card.setBackgroundColor(0xFF2D2D30);
		card.setPadding(20,18,20,18);
		card.setLayoutParams(new LinearLayout.LayoutParams(-1,-2));
		((LinearLayout.LayoutParams)card.getLayoutParams()).setMargins(0,0,0,12);

		android.widget.ImageView icon=new android.widget.ImageView(getActivity());
		icon.setImageResource(iconRes);
		icon.setPadding(0,0,15,0);
		card.addView(icon);

		LinearLayout textCol=new LinearLayout(getActivity());
		textCol.setOrientation(LinearLayout.VERTICAL);

		TextView tvTitle=new TextView(getActivity());
		tvTitle.setText(title);
		tvTitle.setTextColor(0xFFFFFFFF);
		tvTitle.setTextSize(17);
		textCol.addView(tvTitle);

		TextView tvSub=new TextView(getActivity());
		tvSub.setText(subtitle);
		tvSub.setTextColor(0xFFAAAAAA);
		tvSub.setTextSize(13);
		textCol.addView(tvSub);

		card.addView(textCol);
		card.setOnClickListener(onClick);
		return card;
	}
}
